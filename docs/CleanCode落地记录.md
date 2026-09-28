# Clean Code 落地记录

> 本文记录「把业界物联网代码规范与 Clean Code 落到本仓库」这件事**实际改了什么、
> 依据是什么、怎么验证的**。规范本身见 [`代码规范.md`](./代码规范.md)。
>
> 每个阶段都以同一套闸门收尾：

```bash
pwsh scripts/verify.ps1
# 后端 mvn verify（测试 + Spotless + Checkstyle + SpotBugs）  True
# 前端 typecheck + ESLint + Prettier + build                  True
# CLI  ruff check + ruff format + pytest                      True
```

**改动量**：5 个提交、约 110 个文件、+8300 −3000 行（其中大部分是自动格式化）。
**测试**：后端 37 → **59**，CLI 5 → **15**。

---

## 阶段 0 · 规范基线：让规范能拦住人

落地前，三个子项目**没有任何一处可执行的规范约束**。

| 子项目 | 落地前 | 落地后 |
| --- | --- | --- |
| 后端 | pom 里只有编译插件 | Spotless（palantir 格式 4 空格 120 列）+ Checkstyle 10.17 + SpotBugs（effort Max），挂在 `verify` 阶段 |
| 前端 | `tsc && vite build` | ESLint 9 flat config（typescript-eslint / react-hooks / react-refresh）+ Prettier + `typecheck`，`npm run verify` 一条命令 |
| CLI | `dev` extras 里列了 ruff 但**零配置** | `[tool.ruff]` 完整规则集 + pytest 配置（DeprecationWarning 视为错误） |
| 仓库 | 只有 `.gitignore` | `.editorconfig`、`.gitattributes`、`scripts/verify.{ps1,sh}`、`.github/workflows/ci.yml` |

### Checkstyle 规则集的设计取舍

只保留**能自动发现真问题**的规则，缩进/换行/空格/行宽全部交给格式化器，
避免两个工具互相打架。开启的规则里比较关键的是：

- import 卫生（禁止 `*` 导入、未使用导入、`sun.*` 内部 API）
- 控制流必须带花括号、空块必须写原因、switch 必须有 default、禁止 case 穿透
- **public 成员必须有完整 Javadoc**（把上一轮补的注释固化成门槛）
- 工具类必须有私有构造器、一个文件一个顶级类型

**两条有意为之的例外**（写在配置注释里，不是静默忽略）：
SLF4J 惯例的小写 `log` 常量名；Spring Boot 启动类必须保留公开构造器。

### 规范化过程中修掉的真实问题

不是为了让检查通过而调规则，而是规则暴露了真问题：

| 问题 | 处理 |
| --- | --- |
| `antd`、`@ant-design/icons`、`echarts`、`echarts-for-react`、`dayjs` **声明了但全项目零引用** | 删除，少装 71 个包，构建产物体积不变（证明确实没用） |
| `OpsCompare.tsx` 引用了未使用的 `Chips` | 删除（ESLint 报 error） |
| 5 处 `import xxx.*`（含 3 个测试文件） | 改为显式导入 |
| 2 处 `if (...) return x;` 单行无花括号 | 补花括号 |
| pydantic v2 下仍用 `class Config`（v1 写法） | 改用 `model_config = ConfigDict(...)` —— 这条是 pytest 的 DeprecationWarning 闸门逼出来的 |
| CLI 用 `open()` 内建而非 `Path.open()`、一行多语句 | 全部修正 |
| **`BatchResult.failures` 直接暴露内部可变列表** | 规范构造器里 `List.copyOf` 防御性拷贝 + 单测证明外部改原列表不影响结果 |

SpotBugs 共报 8 条，全部围绕「暴露内部可变引用」：DTO 与 Spring 注入属于框架契约
（精确豁免并写明理由），只有 record 那条**真的改了代码**。
另有 1 条是工具不认识 record 规范构造器导致的误报，用单测证明拷贝生效后精确豁免。

---

## 阶段 1 · 结构性清理

### 1.1 最严重的发现：CLI 完全不可用

`inspect_cli/cli.py` 第 19 行 `from .codegen import CodeGenerator` ——
**`codegen.py` 在仓库里从来不存在**。任何 `inspect-cli` 命令都是
`ModuleNotFoundError`，这个子系统等于没在用。

按 CLI 已经在调用的契约补回了它：模板解析（用户模板 → 6 个内置模板）、
Jinja2 严格未定义渲染、落盘、行数统计、上报载荷组装。
**新增 8 个测试**，其中一个用 `ast.parse` 证明生成的脚本语法合法 ——
防止「能生成但跑不起来」这种最难查的问题。

### 1.2 一份概念只留一份实现

| 抽出 | 消除的重复 | 效果 |
| --- | --- | --- |
| `common/RowValues` | 两个 Service 各自维护、且已开始漂移的 `optValue/optStr/optInt/optDouble/mapLong` | 两个文件 435+302 → 389+279 行 |
| `DateRanges.startOfDay/endOfDayExclusive` | 3 个类里各一份 `DateTimeFormatter` + 散落的 `.atStartOfDay().format(TS_FMT)` | 时间边界只有一个出处 |
| `ErrorCodes` | `1001/1004/2001/429/5000` 在控制器、异常处理器、异常工厂里的字面量 | 改口径只改一处 |
| `InspectVocabulary` | 会写进数据库列的领域字符串（`新增`/`更新`/`unregistered`/`unknown`） | 拼错从「看板少数据」变成编译错误 |

占位记录的 `status` 也从 SQL 字符串字面量改成 MyBatis 参数。

### 1.3 拆长文件与数据化

- 前端 `charts.tsx` 里的调色板 → `components/theme.ts`；
  `feedback.tsx` 里的 toast context/`useToast` → `components/toast.ts`。
  两者都是「组件文件里混着非组件导出」，会破坏 Fast Refresh —— 拆完
  **ESLint 0 error / 0 warning**。
- `InspectStats.tsx` 自己维护了五色调色板，与 `theme.ts` 重复 → 改为派生。
- `opsComparison()` 里 5 行写死的 `metrics.add(...)` → `OPS_METRICS` 数据表，
  加指标变成改一行数据而不是改方法体。

### 1.4 清理过期文档与死配置

- `inspect-stats-cloud/CLAUDE.md` 还写着 `CacheConfig`、`TTLLRUCache`、`RateLimiter`、
  `InspectReportController`、`StatsService`、`ClientMapper`、`entity/`、`cache/`
  —— **这些类和包都已经不存在**。重写为与实际结构一致，并补上规范闸门、
  双库可移植性规则与数据契约要点。
- `application.yml` 里 `cache.*` 整段（限流/幂等/字典/统计缓存）指向已删除的缓存子系统；
  `mybatis.type-aliases-package: com.inspectstats.entity` 指向已删除的包。全部删除。

---

## 阶段 2 · 物联网领域规范

### 2.1 时间契约：修一个真实的正确性缺陷

**改动前**：地端上报的 `generated_at` 是 UTC（`+00:00`），而 `DateRanges.parseIso8601`
直接 `toLocalDateTime()` **丢掉了偏移量**，服务端自己产生的时间又用 `LocalDateTime.now()`
（机器本地时间）。结果是**同一个列里混着两个时钟**，相差 8 小时；
查询不报错，但「最近 7 天活跃」「季度统计」的数字就是不对。
另外种子数据用的是 SQLite `datetime('now')`（UTC），三种来源互不一致。

**改动后**：落库一律 UTC；服务端取时间走 `DateRanges.nowTimestamp()/nowUtc()/todayUtc()`；
带偏移量的报文换算到 UTC；不带偏移量的按 UTC 解释（而不是按服务端时区 ——
否则同一份报文在不同部署环境会解析出不同时刻）；前端 `utils/datetime.ts`
在展示与 CSV 导出时换回本地时间。

**验证**：单测钉住 `2026-06-09T18:30:00+08:00` → `10:30`（UTC）、
`...Z` 与不带偏移量的三种写法；实测上报后 `recorded_at` 返回 `11:05`
（本机时间 19:05），确为 UTC。

### 2.2 边端投递：离线队列上限 + 重试策略

- **离线队列原本无上限**：设备离线数周会把磁盘写满，进而拖垮设备上的其它进程。
  现在有**条数**（500）与**占用**（32 MB）两个上限，超限按最旧优先淘汰并告警，
  告警信息里直接点名该调哪两个配置项。
- **重试其实一次都没发生**：urllib3 默认只重试幂等方法，而所有上报都是 `POST`。
  现在显式允许 POST（服务端按 `X-Request-ID` 幂等，重试安全）、
  退避加抖动（现场几十上百台设备同时恢复，没有抖动会一起敲服务端）、
  尊重服务端的 `Retry-After`；建连与读超时分开配置。

**验证**：新增 2 个用例——超条数上限时最旧的被淘汰且最新的保留；
超占用上限时总占用回落到限内。

### 2.3 脱敏：实测中发现的一条泄漏通道

先给应用日志加了 `Logs.maskUrl`（OMRP 链接可能带 `user:password@`，
而日志会长期留存、还会被贴进工单）。实测时用真实报文跑了一遍并 grep 日志，
结果发现**口令仍然出现在日志里** —— 泄漏来自 MyBatis 的 DEBUG 参数日志：

```
DEBUG c.i.m.I.insertSubmitRecord - ==> Parameters: INS-WL-0012(String), A10256(String),
      http://user:secret@10.0.1.50:8080/omrp(String), unknown(String) ...
```

应用层脱敏挡不住这条通道。处理：把 `com.inspectstats.mapper` 固定为 INFO
（应用自身仍是 DEBUG）。再次实测确认：`secret` 不再出现、脱敏后的链接出现、
应用 DEBUG 日志保留。

**这条记进规范**：新增任何「打印请求内容」的组件时，都要检查是否绕过了脱敏。

### 2.4 入口防护与入参边界

- **限流**：`/api/v1/inspect/**` 按 `X-Client-ID`（缺省回退 IP）固定窗口限流，
  超限直接 429、不进业务逻辑。看板查询接口不限流（人在用不会突发，设备会）。
  **实测**：把上限设为 3，前 3 次 200、第 4/5 次 `{"code":429,...}`。
- **日志关联**：`requestId` / `clientId` 进 MDC 并打在每行日志上（线程池复用，
  `afterCompletion` 必须清理，否则陈旧 ID 比没有关联更糟）。实测日志形如
  `INFO [rl-1-190529] [rl-device-1] c.i.service.InspectIngestService - Report ingested: ...`。
- **入参边界**：报文的每个字段加了长度上限，**上限对应数据库列宽** ——
  否则 SQLite 悄悄收下、PostgreSQL 才报错；`X-Request-ID` 在控制器入口就拒绝超长值
  （它落进 `VARCHAR(255)` 的列）；`max_rows` 限定 1..10000
  （部分驱动里 `setMaxRows(0)` 表示「不限制」，与传 0 的意图相反）。

### 2.5 数据保留

`insp_submit_record` 是唯一随时间无限增长的表。新增 `DataRetentionService`：
按保留天数清理，边界是 UTC 的「今天 − N 天」00:00:00，走 `submit_time` 索引。
**默认关闭** —— 删数据不可逆，是否保留取决于现场审计要求；
保留天数小于 1 时抛错而不是静默清空整表。

### 2.6 结构化日志：实现了，评估后又撤掉

按清单做了 `JsonLogLayout`（一行一条 JSON，零依赖）+ `logback-spring.xml`，
构建与测试都过了。但复查时判断**不该留**，已整体删除（见本节末尾的提交）：

| 维度 | 结论 |
| --- | --- |
| 有没有人在用 | 默认关闭，要手动加 profile 才生效 —— 属于「写了但没人开」的功能 |
| 有没有真实需求 | 仓库里没有任何日志采集平台的部署配置；「现场往往收进 ELK/Loki」是推测，不是需求 |
| 有没有替代 | MDC 已把 `requestId` / `clientId` 打在每行文本日志上，配上 `key=value` 正文已可检索 |
| **引入的代价** | **只要 `logback-spring.xml` 存在，Spring Boot 就不再套用自己的默认日志配置**，改为依赖该文件正确 include `defaults.xml` / `console-appender.xml` |

最后一条是关键：为一个没人启用的可选功能，把「应用能否启动」押在一个新配置文件上，不划算 ——
**这个失效面已经真实发生过一次**：注释里出现 `--` 导致 XML 解析失败、应用起不来
（由上下文加载测试当场拦住）。

留下的部分：MDC 关联（`WebConfig` + `logging.pattern.console`）与脱敏。
将来真要接日志平台，两条更省事的路是引入 `logstash-logback-encoder`，
或把 Spring Boot 升到 ≥3.4（内置结构化日志）。

> 这一节保留「做了又删」的记录，而不是直接抹掉：**判断「不需要」的过程本身，
> 比一个静默消失的文件更有参考价值。**

---

## 阶段 3 · 文档

- [`代码规范.md`](./代码规范.md) —— 规范本身：三端闸门、命名、空值与异常、
  错误码、**物联网约定**（UTC 时间、幂等、重试、离线队列、脱敏、限流、保留）、
  双库可移植性、注释要求、测试要求、提交前检查清单。
- 本文 —— 落地过程与证据。
- `inspect-stats-cloud/CLAUDE.md` —— 重写为与代码一致的上手说明。

---

## 复查轮次 · 五条细化要求

上线后又按评审意见做了一轮细化，全部落进规范并由工具固化：

| 要求 | 处理 | 固化方式 |
| --- | --- | --- |
| 1. 有的参数没在 Javadoc 里说明 | 用脚本按「形参 ↔ `@param`」逐一对账，查出 **5 处**（都是 private 方法：`toItem` / `shortenPath` / `optTimestamp` / `buildQuarters` / `extractColumnNames`），已补齐 | Checkstyle 只管「public 成员是否有 Javadoc」，标签完整性靠评审 + 脚本；规范里写明 private 也要成对 |
| 2. `Optional<Integer>` → `OptionalInt`、`Optional<Double>` → `OptionalDouble` | `RowValues` 的 `optInt/optDouble` 换成原始类型版本；`InspectStatsService.metric()`、`OpsReportService` 的整条链路改成 `OptionalDouble` / `OptionalInt`；新增 `intOrNull/doubleOrNull` 供 DTO 边界装箱 | 规范新增取法表（四族取法各自用途）；**Mapper 返回值是唯一例外** —— MyBatis 只识别 `java.util.Optional`，已在 `OpReportMapper` 注释里写明并在服务层立刻转成 `OptionalInt` |
| 3. 浮点判等不要用 `==` | 全仓只查出 1 处（`metric()` 里的 `previous.filter(p -> p != 0.0)`），改为 `Math.abs(value) >= RATIO_EPSILON`（1e-9）并抽出 `isNotZero` | 规范新增「浮点数」小节；前端与 CLI 复查后无同类比较 |
| 4. 减少不必要的空行 | 删掉 **65 处**「开括号后紧跟空行」（类体 / 方法体首行），覆盖 51 个文件 | Checkstyle 新增 `RegexpMultiline` 规则（`\{\r?\n[ \t]*\r?\n`）防回归 —— 规则上线后当场抓到我自己新写的测试文件 |
| 5. `else if` 链要有 `else` | Java 侧只有 `QueryService.stripStringLiterals` 两处状态机分支缺终结 `else`，已补上并写明「这里刻意不处理」 | 规范新增「分支」小节；Checkstyle 的 `MissingSwitchDefault` 已覆盖 switch 的同理要求 |

顺带补了 `RowValuesTest`（5 个用例）：两种数据库的数值类型（Integer/BigInteger、
Double/BigDecimal）、「缺失 vs 真的是 0」、DTO 边界装箱、聚合计数缺失即 0、类型不对不抛异常。
后端用例 59 → **64**。

验证方式：`scripts/verify.ps1` 三端全绿；另外起真实服务实测
`/api/v1/stats/ops-comparison`，并用 SQL 按同一口径手工复算，
确认重构前后数值完全一致（覆盖 7 人、周活跃 7 人、周提交 27 次、频次 3.9、覆盖率 70.0）。

---

## 有意没做的事

写清楚「不做什么」和「做了什么」同样重要：

| 项 | 为什么不做 |
| --- | --- |
| 前端单元测试 | 需要引入测试框架与组件测试基础设施，属于独立工程；目前以 `tsc` + ESLint + 构建为门槛，改数据映射时人工核对接口返回值 |
| 前后端共享类型定义 | 目前靠 DTO 的 `@JsonProperty` 与前端手写接口类型对齐；引入 OpenAPI 代码生成是更大的改造 |
| 结构化 JSON 日志 | 做过又撤掉，理由见 2.6 节 —— 没有采集平台需求，却要让 `logback-spring.xml` 接管 Boot 的默认日志配置 |
| 集中式限流（Redis 等） | 服务当前是单体、无中间件依赖（技术栈约定）。`RateLimiter` 的类注释里写明了多实例部署时该换什么 |
| 分布式追踪（OpenTelemetry） | 同上；MDC 的 requestId 已能串起单次上报的全过程 |
| `components/ui.tsx`（335 行 / 6 个组件）拆分 | 它是内聚的设计系统原语集合，ESLint 无告警；拆成 6 个文件收益不抵改动面 |
| 历史数据的时间迁移 | 时间契约改为 UTC 后，改动前用本地时间写入的行会有 8 小时偏差。dev 库可重灌种子数据；生产库需要一次性迁移脚本 —— 属于部署事项，已在 `代码规范.md` 里写明 |

---

## 交付清单

| 提交 | 内容 |
| --- | --- |
| `1b12708` | 阶段 0：三端规范基线 + 统一校验入口 + CI |
| `7e0f969` | 阶段 1a：补回 `codegen.py`（CLI 恢复可用）+ 后端去重与常量化 |
| `699fd86` | 阶段 1b：前端拆分、指标数据化、重写 `CLAUDE.md` |
| `78e1dac` | 阶段 2a：UTC 时间契约、离线队列上限、重试策略、脱敏、入参边界 |
| `cb81bb2` | 阶段 2b：上报限流、日志关联 ID、数据保留、清理死配置 |
| `b055dae` | 结构化 JSON 日志（**已在下一提交中撤掉**，理由见 2.6 节） |
| 见 `git log` | 最终提交：删除 JSON 日志实现与其配置、更新文档 |

新增文件（规范与基础设施）：

```
.editorconfig                       .gitattributes
.github/workflows/ci.yml            scripts/verify.ps1  scripts/verify.sh
inspect-stats-cloud/config/checkstyle/checkstyle.xml
inspect-stats-cloud/config/spotbugs/spotbugs-exclude.xml
inspect-dashboard/eslint.config.js  inspect-dashboard/.prettierrc.json
inspect-stats-cloud/src/main/java/com/inspectstats/common/{RowValues,ErrorCodes,
    InspectVocabulary,Logs,RateLimiter}.java
inspect-stats-cloud/src/main/java/com/inspectstats/config/WebConfig.java
inspect-stats-cloud/src/main/java/com/inspectstats/service/DataRetentionService.java
inspect-cli/inspect_cli/codegen.py
inspect-dashboard/src/components/{theme.ts,toast.ts}  inspect-dashboard/src/utils/datetime.ts
docs/代码规范.md                    docs/CleanCode落地记录.md
```

被删除的文件（曾经存在过）：

```
inspect-stats-cloud/src/main/java/com/inspectstats/common/JsonLogLayout.java
inspect-stats-cloud/src/test/java/com/inspectstats/common/JsonLogLayoutTest.java
inspect-stats-cloud/src/main/resources/logback-spring.xml      ← 见 2.6 节
```

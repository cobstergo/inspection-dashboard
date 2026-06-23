# AI 生成代码与 AI 生成设计的一致性保障方法论

> 核心命题：AI 在不同会话中独立生成设计文档和实现代码时，如何确保二者一致？
> 
> 关键洞察：**不要把一致性寄托在 AI 的「记忆」或「理解」上，而是用外化的、可验证的中间表示来锁定一致性。**

---

## 一、问题根因

传统开发：设计师 -> 同一份 Figma -> 同一个前端工程师 -> 同一份代码，1 个人脑中的设计意图 = 1 个人脑中的代码意图 -> 一致

AI 开发：你 -> AI 会话 A（设计）-> 你 -> AI 会话 B（编码），两次独立推测 x 两个独立上下文 -> 不一致

三个断层：

| 断层 | 表现 | 后果 |
|------|------|------|
| 语义断层 | 设计用自然语言描述，AI 自行解读 | 同样的描述，不同 AI 会话理解不同 |
| 约束断层 | 设计时的决策没有传递到编码会话 | ORM 选型、命名规范、目录结构各自决定 |
| 验证断层 | 代码写完了才和设计对比，发现不一致 | 返工成本高，且容易遗漏 |

---

## 二、五大核心方法论

### 方法论 1：Design Tokens（设计令牌化）

来源：W3C DTCG（Design Tokens Community Group）、Google DESIGN.md

核心思想：设计值不是 prose 描述，而是 machine-readable 的键值对。

错误（自然语言）：「主色调是深蓝 #1A73E8，按钮圆角 8px，字体 14px」

正确（设计令牌）：
  colors.primary: '#1A73E8'
  rounded.button: '8px'
  typography.body.fontSize: '14px'
  button-primary.backgroundColor: '{colors.primary}'

工作流：
1. 编写 DESIGN.md（YAML 前导 -> 机器可读；Markdown 主体 -> 人类可读）
2. 验证：npx @google/design.md lint DESIGN.md（检查令牌引用完整性、WCAG 对比度）
3. 导出：npx @google/design.md export --format tailwind DESIGN.md > tailwind.theme.json
4. AI 编码时加载 DESIGN.md 进入 context，所有颜色/间距/圆角必须引用令牌
5. 设计变更时：npx @google/design.md diff DESIGN.md DESIGN-v2.md 发现回归

关键原则：设计令牌是「单一真相源」。前端 CSS 变量、Tailwind 配置、组件库主题统统从令牌生成。

---

### 方法论 2：Contract-First（契约优先）

来源：OpenAPI/Swagger、GraphQL Schema

核心思想：写任何实现代码前，先用机器可读格式定义接口契约。同一份契约约束后端、前端、CLI。

工作流：
1. 你和 AI 讨论需求，AI 生成 OpenAPI 草稿
2. 审查草稿：字段名、类型、枚举值是否正确
3. 运行 openapi-generator validate 确保规范合法
4. 签入 api-spec.yaml 到仓库
5. 后端 AI 编码时，从 api-spec 生成 Controller 骨架 + 契约测试
6. 前端 AI 编码时，从 api-spec 生成 TypeScript 类型 + axios 请求函数
7. CLI AI 编码时，从 api-spec 生成 Click 命令参数

关键原则：契约文件签入仓库后，后端 / 前端 / CLI 三方 AI 会话各读同一份，杜绝各自发挥。

---

### 方法论 3：ADR（架构决策记录）

来源：Michael Nygard, ThoughtWorks

核心思想：把设计决策写成结构化文档（上下文 -> 决策 -> 后果），AI 编码时包含在 context 中。

文件格式：
- 状态：已采纳
- 上下文：项目需同时支持 SQLite（开发）和 PostgreSQL（生产）。JPA 自动 DDL 在不同数据库行为不一致。
- 决策：使用 MyBatis 3 + 手写 SQL，利用 databaseId 机制处理双数据库。
- 后果（正面）：SQL 完全可控，跨库兼容性显式管理
- 后果（负面）：需手写 SQL，代码量多于 JPA 自动生成
- 约束：所有 SQL 必须能在 SQLite 和 PostgreSQL 上都运行

工作流：
1. 关键决策出现时（选库、选框架、选协议），立即写 ADR
2. 存入 docs/adr/ 目录
3. AI 编码时加载相关 ADR -> 不会生成违反决策的代码
4. 代码审查时以 ADR 为准 -> 违反 ADR 即打回

关键原则：ADRs 把设计约束从「你脑中」外化为「文件」，AI 读到了就不会违反。

---

### 方法论 4：BDD（行为驱动开发）

来源：Dan North, Cucumber/Gherkin

核心思想：用 Given-When-Then 格式写可执行的业务场景，比需求文档强在「可验证」。

示例场景：
  Scenario: 按状态筛选巡检项
    Given 系统中存在 2 个已完成和 1 个失败的巡检项
    When 用户在仪表盘选择筛选条件为「已完成」
    Then 表格只显示 2 条巡检项
    And 统计卡片显示「已完成: 2」

  Scenario: 空状态仪表盘
    Given 系统中没有任何巡检项
    When 用户打开仪表盘
    Then 显示空状态插画
    And 提示文字为「暂无巡检数据」

工作流：
1. 你和 AI 一起写 Gherkin 场景（覆盖正常流、边界、异常）
2. 审查场景完备性
3. AI 实现时，每个场景 = 一个自动化测试
4. 每次代码变更后运行 behave features/ -> 通过 = 代码行为符合设计意图，失败 = 代码偏离了设计

关键原则：BDD 场景是「可执行的设计文档」。设计改 -> 场景改 -> 测试挂 -> 代码必须跟上。

---

### 方法论 5：Two-Stage Verification（两阶段验证）

来源：从 AI 辅助开发实践推导

核心思想：AI 生成的代码需要两个独立审查：1) 是否符合设计，2) 代码质量如何。

审查者 A（Spec Compliance）-> 「代码是否符合设计文档和 API 契约？」
审查者 A 通过后 -> 审查者 B（Code Quality）-> 「代码是否有安全漏洞、逻辑错误、性能问题？」

审查者 A（Spec Compliance）检查项：
- API 响应字段名和类型是否匹配 api-spec.yaml
- UI 颜色/间距是否引用 DESIGN.md 令牌
- 是否违反任何 ADR 决策
- BDD 场景是否全部通过

审查者 B（Code Quality）检查项：
- 安全：硬编码密钥、SQL 注入、XSS
- 逻辑：空指针、未处理异常、死循环
- 性能：N+1 查询、未使用索引
- 风格：命名规范、重复代码

关键原则：两个审查者都是独立 AI 子代理，和实现者不共享上下文。

---

## 三、统一端到端流程（7 阶段）

Phase 1 DESIGN -> 产出 DESIGN.md + ARCH.md + ADRs
Phase 2 CONTRACT -> 产出 api-spec.yaml + tokens.json
Phase 3 PLAN -> 产出 impl-plan.md（精确到文件路径 + 验证步骤）
Phase 4 SPECIFY -> 产出 BDD *.feature 文件 + 测试桩（全部 RED）
Phase 5 IMPLEMENT -> TDD 循环：RED -> GREEN -> 验证 -> 全量 -> REFACTOR -> COMMIT
Phase 6 VERIFY -> 静态扫描 + 审查者 A（Spec）+ 审查者 B（Quality）+ 视觉回归
Phase 7 ITERATE -> 设计变更 -> 重新走 Phase 3-6

---

### Phase 1: DESIGN（设计阶段）

| 步骤 | 操作 | 产出 |
|------|------|------|
| 1 | 你和 AI 讨论设计方向 | 自然语言需求描述 |
| 2 | AI 将设计转化为 DESIGN.md | YAML tokens + markdown 原理 |
| 3 | 运行 npx @google/design.md lint 验证 | 令牌完整性 + WCAG 对比度报告 |
| 4 | AI 将架构决策转化为 ADR | 每个决策一个 .md 文件 |
| 5 | AI 生成 ARCH.md | 系统架构图 + 模块关系 + 技术选型 |
| 6 | 全部签入 docs/design/ | 设计基线 |

验收标准：
- DESIGN.md 通过 lint（零令牌引用错误 + WCAG 达标）
- 每个关键决策有对应 ADR
- ARCH.md 中的模块划分和代码目录结构一致

---

### Phase 2: CONTRACT（契约阶段）

| 步骤 | 操作 | 产出 |
|------|------|------|
| 1 | 从 ARCH.md 提取模块间接口 | 接口清单 |
| 2 | AI 生成 OpenAPI 3.0 规范 | api-spec.yaml |
| 3 | 审查字段名、类型、枚举值、错误码 | 修正后的 api-spec |
| 4 | openapi-generator validate | 合法性确认 |
| 5 | 从 DESIGN.md 导出 tokens.json | 前端可用的令牌文件 |
| 6 | 签入 docs/contract/ | 契约基线 |

验收标准：
- api-spec.yaml 通过 OpenAPI 验证
- 后端 / 前端 / CLI 都能从 api-spec 生成代码骨架
- tokens.json 中的值和 DESIGN.md 完全一致

---

### Phase 3: PLAN（计划阶段）

| 步骤 | 操作 | 产出 |
|------|------|------|
| 1 | 选择功能，阅读相关 api-spec 端点和 ADR | 上下文理解 |
| 2 | AI 生成实现计划（精确到文件路径 + 代码骨架） | impl-plan.md |
| 3 | 审查计划粒度（每任务 2-5 分钟） | 修正后的计划 |
| 4 | 签入 docs/plans/ | 执行蓝图 |

验收标准：
- 计划中的文件路径和项目结构一致
- 每个任务有明确的验证步骤
- 任务间依赖关系清晰

---

### Phase 4: SPECIFY（规格化阶段）

| 步骤 | 操作 | 产出 |
|------|------|------|
| 1 | AI 根据 api-spec 生成 BDD 场景 | *.feature 文件 |
| 2 | 覆盖：正常流 + 边界值 + 错误路径 | 完备的场景集 |
| 3 | 写测试桩（空函数） | test_*.py |
| 4 | 运行测试 -> 确认全部 FAIL（RED） | RED 确认 |

验收标准：
- 每个 API 端点至少 3 个 BDD 场景
- 全部测试桩编译通过但运行失败
- 失败原因正确（功能缺失，而非语法错误）

---

### Phase 5: IMPLEMENT（实现阶段）— TDD 循环

对计划中的每个任务循环执行：

1. RED — 运行对应的失败测试，确认失败原因正确
2. GREEN — 写最少代码让测试通过
3. 验证 — 运行该测试 -> PASS
4. 全量 — 运行全部测试 -> 无回归
5. REFACTOR — 清理重复代码、改进命名
6. COMMIT — git commit -m 'feat: ...'

验收标准：
- 严格遵循 RED-GREEN-REFACTOR（不跳过任一阶段）
- 全量测试通过、零警告
- 每个任务独立 commit

---

### Phase 6: VERIFY（验证阶段）

| 步骤 | 操作 | 检查项 |
|------|------|--------|
| 1 | 静态扫描 | 密钥、注入、危险函数 |
| 2 | 审查者 A（Spec Compliance） | API 匹配 api-spec、UI 引用 DESIGN.md、不违反 ADR |
| 3 | 审查者 B（Code Quality） | 安全漏洞、逻辑错误、性能问题 |
| 4 | 视觉回归测试 | Playwright 截图对比 |
| 5 | 全部通过 -> commit | git commit -m '[verified] ...' |

验收标准：
- 两个审查者都返回 passed
- 无新增安全漏洞
- 无测试回归
- 视觉截图和设计稿一致

---

### Phase 7: ITERATE（迭代阶段）

| 步骤 | 操作 | 产出 |
|------|------|------|
| 1 | 修改 DESIGN.md 或 api-spec.yaml | 更新后的设计文档 |
| 2 | npx @google/design.md diff 检查设计回归 | 破坏性变更清单 |
| 3 | openapi-diff 检查 API 破坏性变更 | 兼容性报告 |
| 4 | 重新走 Phase 3-6 | 更新后的代码 |

---

## 四、目录结构建议

project-root/
  docs/
    design/
      DESIGN.md              # 视觉设计令牌（机器可读 + 人类可读）
      ARCH.md                # 系统架构
    adr/
      001-database-choice.md # 数据库选型决策
      002-orm-choice.md      # ORM 选型决策
      003-json-naming.md     # JSON 命名规范决策
    contract/
      api-spec.yaml          # OpenAPI 3.0 契约
      tokens.json            # 导出的设计令牌（给前端用）
    plans/
      2026-06-16-feature-x.md # 功能实现计划
  src/                       # 源代码
  tests/                     # 测试（含 BDD 场景）

---

## 五、底层逻辑

五个方法论共享同一个模式：约束外化 -> 自动化验证 -> 闭环反馈

| 约束外化 | 自动化验证 | 闭环反馈 |
|----------|-----------|---------|
| 设计令牌 | 令牌 lint | 设计 diff -> 发现回归 |
| API 契约 | 契约测试 | 契约 diff -> 发现破坏性变更 |
| ADR | 审查者 A 检查 | 违反 ADR -> 打回 |
| BDD 场景 | behave 执行 | 场景失败 -> 代码未达标 |
| TDD | 测试框架 | 测试失败 -> 立即修复 |

一句话总结：把「AI 应记住你的偏好」这个不可靠的假设，替换为「AI 应读取并遵守外化的约束文件」这个可验证的流程。

---

## 六、关键原则速查

| # | 原则 | 含义 |
|---|------|------|
| 1 | 单一真相源 | 每个设计值只在一处定义（令牌、契约、ADR） |
| 2 | 先约束，后实现 | 设计文档签入仓库后，才开始编码 |
| 3 | 约束外化 | 所有设计决策写成文件，不在脑中 |
| 4 | 自动化验证 | 人类审查太慢 -> 用 lint / diff / 测试 / 子代理 |
| 5 | 独立审查 | 实现者和审查者不能是同一个 AI 会话 |
| 6 | TDD 铁律 | 先写失败测试，看到它失败，再写代码 |
| 7 | 设计即代码 | 设计文档也是代码，受版本控制，可 diff |
| 8 | 闭环反馈 | 设计变更 -> 重新验证 -> 发现问题 -> 修复 |

---

## 七、反模式（要避免的）

| 反模式 | 为什么危险 | 正确做法 |
|--------|-----------|---------|
| 直接在编码会话中讨论设计 | 设计决策不会被记录，下次 AI 不知道 | 设计决策写入 ADR 后再编码 |
| 口头告诉 AI「记住这个规范」 | AI 跨会话不记忆 | 规范写入文件，每次加载 |
| 代码写完才对比设计 | 返工成本高，容易遗漏 | 审查者 A 在 commit 前检查 |
| 用一个 AI 同时审查设计和代码 | 两个审查需要不同视角 | 分成两个独立子代理 |
| 设计文档只写 prose 不写 tokens | AI 无法精确消费 | 同时提供 YAML tokens + prose |
| 跳过 TDD「这次简单」 | 没有测试 = 没有可验证的设计 | 再简单也要走 RED-GREEN |
| ADR 只写决策不写后果 | 后来者不知道为什么这样选 | 上下文 -> 决策 -> 后果 三段式 |

---

## 八、业界领先的方法和理论

### 8.1 标准和规范层

#### W3C DTCG（Design Tokens Community Group）

这是目前设计令牌领域最权威的国际标准，2024-2025 年进入成熟阶段。

DTCG 的核心贡献：
- 设计令牌的标准化 JSON 格式，支持 color、dimension、fontFamily、duration 等类型
- 令牌可以引用令牌（别名机制），如 `{color.primary.500}`
- 令牌可以有 mode（亮色/暗色/高对比度）
- 与平台无关的中间表示，一份令牌可生成 iOS、Android、Web 等多平台代码

它对一致性的意义：DTCG 让设计工具（Figma、Sketch）和代码（CSS、SwiftUI、Jetpack Compose）共享同一个令牌定义。设计改 -> 令牌文件变 -> CI 检测到 diff -> 代码端自动感知。

| 实现 | 说明 |
|------|------|
| Style Dictionary（Amazon） | 从令牌 JSON 生成 iOS/Android/Web 的平台代码 |
| Tokens Studio（Figma 插件） | 在 Figma 中管理 DTCG 令牌，push 到 GitHub |
| Google DESIGN.md | 在 DTCG 基础上加了 prose 说明和 lint 规则 |

#### OpenAPI / AsyncAPI / Smithy — 接口契约标准

| 标准 | 定位 | 一致性保障机制 |
|------|------|---------------|
| OpenAPI 3.1 | REST API 描述 | Schema 校验 + 代码生成 + 契约测试 |
| AsyncAPI | 事件驱动 API 描述 | 消息格式校验 + 事件契约 |
| Smithy（Amazon） | 协议无关的 API 建模语言 | Trait 系统 + 严格验证 + 多协议导出 |
| GraphQL Schema | 数据查询语言 | 强类型 + 内省 + schema diff |

**Amazon Smithy 的 Trait 系统**（最精巧的一致性机制）：

```
@readonly       -> 声明操作为只读 -> 代码生成器不产生写操作
@paginated      -> 声明分页     -> 自动生成分页参数和遍历代码
@idempotent     -> 声明幂等     -> 自动生成重试逻辑
@sensitive      -> 标记敏感字段 -> 日志/监控自动脱敏
```

这些 trait 在契约层面声明了约束，然后由工具链确保代码实现遵守这些约束。

---

### 8.2 理论和方法论层

#### Model-Driven Engineering（MDE）/ MDA

**来源**：OMG（Object Management Group），2001 年

**核心理论**：用「模型」作为软件开发的中心产物，模型经过一系列变换生成代码。

```
传统 MDE 四层：
  CIM（计算无关模型）-> PIM（平台无关模型）-> PSM（平台特定模型）-> Code

应用到 AI 辅助开发：
  自然语言需求 -> 结构化设计文档 -> 实现计划 -> 平台代码
  （CIM 角色）   （PIM 角色）      （PSM 角色）  （Code 角色）

  每层之间的变换是可验证的：
  你可以在 PIM -> PSM 这一步检查「计划中的 API 端点是否全部对应 api-spec 定义」
```

**对一致性的贡献**：MDE 的理论贡献在于「模型变换的可追溯性」——每一步变换都有明确的映射规则，可以自动验证平级步骤之间的对应关系。

#### Property-Based Testing（属性驱动测试）

**来源**：John Hughes（QuickCheck, Haskell）

**核心理论**：不写「输入 X，期望 Y」的测试用例，而是声明系统必须满足的「不变量」。测试框架自动生成大量随机输入验证不变量。

```
传统测试：
  输入：status = "completed"，期望：返回 2 条记录

属性测试：
  声明：对于任意合法 status 值，返回的 items 数量 >= 0
  声明：返回的每个 item.status 必须等于请求的 status 参数值
  声明：返回的 JSON 字段名全部是 snake_case
  声明：分页参数 pageSize > 0 时，返回的 items 数量 <= pageSize
```

工具：Python: Hypothesis / Java: jqwik / JS: fast-check / Haskell: QuickCheck

#### Lightweight Formal Methods（轻量级形式化方法）

**来源**：Daniel Jackson（MIT），《Software Abstractions》

**核心理论**：不需要完整的数学证明，而是用轻量级工具描述和验证关键设计约束。

- **Alloy**（MIT）：声明数据模型约束，在小范围内穷举所有可能场景自动验证
- **TLA+**（Leslie Lamport）：Amazon AWS 用它验证了 S3、DynamoDB 等核心服务的分布式一致性

#### LLM-as-Judge（大模型即评判者）

**来源**：2023-2025 AI 评估方向（MT-Bench、AlpacaEval）

**核心理论**：用另一个强 LLM 作为「评判者」，评估 AI 生成的产出质量。这是 delegate_task 审查者模式的理论基础。

关键设计原则（来自 LLM 评估社区）：
- Positional Bias（位置偏见）：评判者倾向于选择第一个选项 -> 交换顺序跑两次，一致才算
- Verbosity Bias（长度偏见）：评判者倾向更长的回答 -> 只看设计文档中的具体约束
- Self-Enhancement Bias（自利偏见）：评判者对同一模型更宽容 -> 不能是同一模型同一会话

#### Self-Consistency / Chain-of-Verification

**来源**：Wang et al. 2022 / Google DeepMind 2023

```
Self-Consistency（自洽性）：
  同一个 prompt 跑 N 次 -> 取多数票结果
  应用：AI 生成代码后，跑 5 次一致性检查，4/5 通过 => 高置信度

Chain-of-Verification（验证链）：
  第1步：AI 审查代码，"发现 3 处不一致"
  第2步：AI 自问 "审查结果对吗？" -> 逐一验证每个发现
  第3步：修正误报，保留真实发现
```

---

### 8.3 工业实践和工具链

#### Figma -> Code 的设计一致性工具

| 工具 | 机制 | 一致性保障方式 |
|------|------|---------------|
| Figma Dev Mode + Code Connect | 组件文档和代码组件绑定 | 设计组件直接映射到代码组件名 |
| Anima | Figma -> React/Vue 代码生成 | 生成代码引用设计令牌，非硬编码 |
| Locofy | Figma -> 前端代码 | 自动提取设计令牌，生成可维护代码 |
| Builder.io | Figma -> 跨框架代码 | AI 识别设计模式，映射到组件库 |

**Figma Code Connect** 的精髓：在 Figma 中给组件标记对应的代码组件路径和 props，建立设计到代码的双向链接。

#### Design System Testing（Chromatic / Storybook）

Chromatic + Storybook 是目前设计一致性测试的工业标杆：

1. 组件在 Storybook 中渲染（每个变体独立渲染）
2. Commit 时 Chromatic 截取每个组件的截图
3. Chromatic 对比当前截图 vs 基线截图
4. 差异发给设计/开发审查，确认是否为预期变更
5. AI 辅助：自动判断截图差异是否为「有意义的视觉变化」

#### API Contract Testing（Pact / Dredd / Schemathesis）

| 工具 | 机制 | 一致性保障 |
|------|------|-----------|
| Pact | 消费者驱动的契约测试 | 前端定义期望 -> 后端验证 |
| Dredd | OpenAPI -> HTTP 请求 | 自动根据 api-spec 发请求并验证响应格式 |
| Schemathesis | 属性测试 + OpenAPI | 自动生成大量请求，验证响应是否符合 schema |
| Prism（Stoplight） | API mock proxy | 根据 api-spec 拦截请求并校验，不一致立即报错 |

**Schemathesis 尤其强大**——把 Property-Based Testing 和 API 契约结合在一起：为每个端点生成数百个合法和非法请求，验证响应是否和 schema 完全一致。

#### 大公司的内部实践

| 公司 | 方法 | 核心机制 |
|------|------|---------|
| Amazon | API-first + Smithy | 契约驱动，Trait 约束自动化 |
| Google | DESIGN.md + Material 3 令牌 | 设计令牌 -> 多平台代码生成 |
| Meta | StyleX | 编译时设计令牌编译，不存在组件遗忘更新 |
| Microsoft | Fluent Design Tokens | 令牌体系 + 跨平台一致性平台 |
| Shopify | Polaris | 设计系统 + React 组件严格对应 |

---

### 8.4 前沿方向（2024-2026）

#### Intent-Based Verification

从自然语言需求直接推导出验证条件：

```
需求："用户删除巡检项后，统计数字必须实时更新"

传统：你手写测试用例验证

Intent-Based：
  AI 从需求文本提取实体（巡检项、统计数字）、触发条件（删除事件）、
  约束（实时更新），自动生成验证代码和监控探针
```

#### Digital Twin for Software

工业界的「数字孪生」概念正在进入软件工程：设计模型（期望行为）和运行时行为实时对比，发现偏差即告警。

#### Coding Agent 的内置一致性约束

AI 编码工具的未来演进方向：

```
当前：AI 根据自然语言描述生成代码 -> 约束只存在于 prompt 文本中
演进中：AI 读取 .design-tokens.json、.api-spec.yaml -> 约束结构化注入
未来：AI 编码 agent 内置「一致性守护」模块 -> 生成代码同时运行验证，
      不通过的代码不会作为建议输出
```

---

## 九、选型建议

结合不同项目阶段的落地优先级：

| 优先级 | 方法/工具 | 投入 | 收益 |
|--------|----------|------|------|
| **P0** | ADRs + OpenAPI（Smithy 风格） | 低（写文档） | 高（结构化的设计约束） |
| **P0** | delegate_task 两阶段审查 | 低（用已有能力） | 高（独立视角审查） |
| **P1** | Schemathesis / Dredd 契约测试 | 中（配置 pipeline） | 高（自动化 API 验证） |
| **P1** | Property-Based Testing（Hypothesis/jqwik） | 中（写属性声明） | 高（发现边界 bug） |
| **P2** | Chromatic + Storybook 视觉回归 | 中（搭 CI） | 高（UI 一致性） |
| **P2** | DESIGN.md + Style Dictionary | 中（建令牌体系） | 中（设计令牌自动化） |
| **P3** | Alloy 轻量形式化验证 | 高（学习曲线） | 中（关键约束保证） |

> **策略**：先用 P0 + P1 建立自动化验证管道，再逐步引入 P2 的工业工具，最后在关键模块上考虑 P3 的形式化方法。

---

## 十、AI 设计一致性检查修复闭环

### 10.1 闭环架构

三个独立 AI 角色，一个完整闭环：

```
                      ┌── 有违规？──→ 修复者 ──→ 修复代码 ──┐
                      │                                      │
  实现者 ──→ 审查者A ─────────────────────────────────────┤
    ↑           │                                            │
    │           └── 无违规？──→ 审查者B ──→ 通过 ──→ [verified] commit
    │                                │
    └──── 修复后重新验证（最多2轮）────┘
```

**铁律**：三个角色不能是同一个 AI 会话。审查者不知道实现者怎么想的，修复者不知道审查者为什么这样判断。

### 10.2 各角色职责

| 角色 | context | 产出 |
|------|---------|------|
| **实现者** | 任务描述 + 现有代码 | git diff（代码变更） |
| **审查者A**（设计合规） | DESIGN.md + api-spec + ADRs + git diff | 违规清单（含 fix_hint）|
| **修复者** | 违规清单（无设计文档） | 修复后的代码 |
| **审查者B**（代码质量） | git diff（无设计文档） | 安全/逻辑/性能问题 |
| **提交** | 两者通过 | `git commit -m "[verified] ..."` |

### 10.3 审查者 A 的三维度检查

```
维度1: API 契约一致性（api-spec.yaml）
  - Response 字段名 = api-spec 中定义的字段名（精确匹配）
  - 字段类型匹配（string ≠ integer）
  - 枚举值在 api-spec 的 enum 列表中
  - required 字段全部存在

维度2: 架构决策合规（docs/adr/*.md）
  - 读取全部 ADR 文件
  - 检查代码是否违反任何决策
  - 例：ADR 规定 MyBatis → 代码出现 @Entity → 违规
  - 例：ADR 规定 snake_case → @JsonProperty 用 camelCase → 违规

维度3: 设计令牌合规（DESIGN.md，前端代码）
  - 是否有硬编码 hex 颜色值
  - 是否有硬编码 px/rem 间距/圆角值
  - 字体大小是否匹配 DESIGN.md 的字号体系
```

### 10.4 违规 JSON 格式

```json
{
  "design_compliant": false,
  "violations": [
    {
      "file": "src/components/Dashboard.tsx:45",
      "rule": "DESIGN.md colors",
      "issue": "硬编码颜色 #1A73E8",
      "fix_hint": "将第45行的 '#1A73E8' 替换为 'var(--color-primary)'。颜色值已在 DESIGN.md colors.primary 中定义为 '#1A73E8'。"
    },
    {
      "file": "src/controller/ItemController.java:32",
      "rule": "ADR-003 snake_case",
      "issue": "@JsonProperty 使用了 camelCase 命名",
      "fix_hint": "删除第32行的 @JsonProperty('inspectionStatus') 注解。项目已在 Jackson 全局配置 snake_case，不需要单独注解。如果必须保留，请改为 @JsonProperty('inspection_status')。"
    }
  ],
  "summary": "2 violations: 1 hardcoded color, 1 non-snake_case field"
}
```

fix_hint 是关键——修复者不看设计文档，只能靠 fix_hint 操作。fix_hint 必须包含「在哪个文件 + 哪一行 + 改成什么 + 为什么这样改」。

### 10.5 修复者约束

```
修复者 context = 只有违规清单（没有设计文档）

铁律：
1. 只修 violation 列表里的问题，一字不多改
2. 按 fix_hint 逐条操作
3. 不重构、不优化、不「顺便改」
4. 修复后运行所有相关测试
5. 如果修复导致测试失败 → 撤销修复 → 报告
```

为什么修复者不看设计文档？
- 防止「自发现」审查者没发现的问题 → 范围蔓延
- 修复者的唯一任务来源 = 审查者的违规清单
- 保证每次修复的范围可预期、可审计

### 10.6 轮次控制

```
第 1 轮: 实现者 → 审查者A（3个违规）→ 修复者 → 修复
第 2 轮: 修复者 → 审查者A（0个违规）→ ✅ 通过

若第 2 轮仍有违规 → 修复者再修一次 → 审查者A 再查
若第 3 轮仍有违规 → ⛔ 停止自动修复 → 人工介入
```

最多 2 轮自动修复。超过说明不是机械错误，而是设计理解有偏差，人必须介入。

### 10.7 审查者 A delegate_task 模板

参考 skill `design-consistency-verification` 中的完整模板。

核心要点：
- goal 明确声明「你是设计合规审查者」
- context 包含全部设计文档路径 + static scan 结果 + git diff
- 要求返回严格 JSON，fail-closed（任何违规 = false）
- toolsets 设为 ["terminal", "file"]，不给 session_search/memory 防止访问原始对话

### 10.8 审查者 B delegate_task 模板

审查者 B 在审查者 A 通过后才执行。context 只有 git diff，没有设计文档。

检查项（优先级由上到下）：
- 安全：硬编码密钥、SQL 注入、XSS、路径遍历
- 逻辑：空指针、未处理异常、竞态条件
- 性能：N+1 查询、缺失索引
- 风格：命名违规、重复代码

### 10.9 闭环伪代码

```python
def verify_and_fix_design_consistency():
    diff = get_git_diff()
    static_findings = run_static_scan(diff)

    # 阶段1: 设计一致性（最多3次尝试 = 1次初始 + 2次修复）
    for round in range(3):
        result = spec_reviewer(diff, static_findings, design_docs)
        if result.design_compliant:
            break
        if round == 2:
            escalate_to_user(result.violations)
            return FAILED
        fixer(result.violations)
        diff = get_git_diff()  # 刷新 diff

    # 阶段2: 代码质量（最多3次尝试）
    for round in range(3):
        result = quality_reviewer(diff)
        if result.passed:
            break
        if round == 2:
            escalate_to_user(result.issues)
            return FAILED
        fixer(result.issues)
        diff = get_git_diff()

    # 全部通过
    git_commit("[verified] feature description")
    return PASSED
```

### 10.10 融入 7 阶段流程

这个闭环对应 7 阶段流程的 **Phase 6 — VERIFY**：

```
Phase 5: IMPLEMENT（实现者）
    |
Phase 6: VERIFY
    ├── Static scan（grep 静态扫描）
    ├── 审查者A（设计一致性）← 违规？→ 修复者 → 重查（最多2轮）
    ├── 审查者B（代码质量）  ← 问题？→ 修复者 → 重查（最多2轮）
    └── Commit [verified]
    |
Phase 7: ITERATE
```

---

## 十一、全球关键实践

### 11.1 设计系统层面的关键实践

| 组织 | 实践 | 核心机制 |
|------|------|---------|
| **Google** | DESIGN.md 规范 + Material 3 令牌 | 开源的设计令牌规范文件，可直接 lint / diff / export |
| **Amazon** | Smithy API 建模 + Style Dictionary | Trait 约束在契约层面声明，工具链自动执行 |
| **Meta** | StyleX 编译时令牌 | 设计令牌在编译时编译为原子 CSS，不存在运行时遗忘 |
| **Microsoft** | Fluent Design Tokens | 跨平台（Win/Web/iOS/Android）令牌体系，集中管理一致性 |
| **Shopify** | Polaris Design System | 设计组件和 React 组件 1:1 严格对应，设计即代码 |
| **Adobe** | Spectrum Design System + DNA | 设计令牌 + 跨产品的组件库，自动同步机制 |
| **Salesforce** | Lightning Design System | 设计令牌 + SLDS Validator（自动检查一致性） |
| **Uber** | Base Design System | 跨 Web/iOS/Android 令牌 + Figma 同步插件 |

### 11.2 工具链关键实践

| 工具 | 领域 | 一致性机制 |
|------|------|-----------|
| **Chromatic + Storybook** | UI 视觉回归 | 每个 commit 截图 vs 基线，AI 判断差异是否为有意变更 |
| **Schemathesis** | API 契约验证 | 基于 OpenAPI 自动生成属性测试，验证响应格式完全匹配 |
| **Pact** | 消费者驱动契约 | 前端定义期望 → 后端验证，契约双向约束 |
| **Style Dictionary** | 设计令牌平台导出 | 一份 JSON 令牌 → iOS/Android/Web 多平台代码 |
| **Figma Code Connect** | 设计-代码映射 | 设计组件直接对应代码组件文件路径和 props |
| **Percy** | 视觉审查 | 自动化截图对比 + 跨浏览器一致性检查 |
| **Alloy** (MIT) | 轻量形式化验证 | 声明设计约束 → 小范围穷举验证 |
| **TLA+** | 分布式一致性验证 | Amazon 验证 S3/DynamoDB 核心设计约束 |

### 11.3 学术/理论前沿

| 方向 | 代表工作 | 关键贡献 |
|------|---------|---------|
| **LLM-as-Judge** | MT-Bench, AlpacaEval (2023-2025) | 用独立 LLM 评估 AI 产出的质量，已扩展到代码领域 |
| **Chain-of-Verification** | Google DeepMind (2023) | AI 先审查 → 自问审查结果正确吗 → 修正误报 |
| **Self-Consistency** | Wang et al. (2022) | 多次独立审查取多数票，降低单次误判率 |
| **Property-Based Testing** | QuickCheck/ Hypothesis | 声明不变量 → 自动生成海量测试 → 验证全局约束 |
| **Digital Twin for Software** | 工业界新兴方向 | 设计模型和运行时行为实时对比，偏差即告警 |
| **Intent-Based Verification** | 前沿方向 (2025+) | 从自然语言需求直接推导验证条件，不依赖手写测试 |
| **Model-Driven Engineering** | OMG (2001+), Langium (2023+) | 模型作为首要产物，代码由模型变换生成，可追溯 |

### 11.4 关键实践总结：五个可复制的模式

**模式 1: 令牌作为唯一真相源（Google/Amazon/Meta/Microsoft 共性）**

```
设计值 → 令牌 JSON → 多平台代码自动生成
                    → CI diff 检测变更
                    → 代码引用令牌，非硬编码
```

**模式 2: 契约驱动的三方验证（Amazon/Stripe/Shopify 共性）**

```
API 契约 → 后端生成骨架 + 验证响应格式
         → 前端生成类型 + 验证请求格式
         → 自动 mock + 契约测试（Pact/Schemathesis）
```

**模式 3: 独立审查者模式（LLM-as-Judge + 2-Stage Review）**

```
AI 审查者 vs AI 实现者：不共享上下文、不共享会话
审查者只看规范文档 + 代码产出，不知道实现过程
多个审查者独立判断取多数（Self-Consistency）
```

**模式 4: 视觉回归自动化（Chromatic/Percy 模式）**

```
每个 commit → 组件截图 → 与基线对比 → AI 判断差异
有变更 → 推给设计/开发审查 → 确认或拒绝
```

**模式 5: 编译时强约束（Meta StyleX 模式）**

```
设计令牌 → 编译时注入 → 原子 CSS
设计改令牌 → 重新编译 → 所有组件自动更新
不存在「运行时遗忘」的问题
```

### 11.5 落地路线图

```
阶段1（本周）:
  - 建立 docs/design/DESIGN.md
  - 建立 docs/contract/api-spec.yaml
  - 建立 docs/adr/（关键决策）
  → 交付物：三份设计文档

阶段2（本月）:
  - 启用 delegate_task 两阶段审查（加载 design-consistency-verification skill）
  - 配置 static scan（grep 关键字检查）
  → 交付物：每次 commit 自动检查

阶段3（本季）:
  - 引入 Schemathesis 契约测试（API 自动验证）
  - 引入 Hypothesis/jqwik 属性测试（全局约束验证）
  → 交付物：自动化 API 测试套件

阶段4（下半年）:
  - Chromatic + Storybook 视觉回归（UI 一致性）
  - Style Dictionary 令牌导出（多平台设计令牌）
  → 交付物：完整的自动化验证管道
```

---

> **文档版本**: v1.1
> **最后更新**: 2026-06-16
> **关联 Skill**: `design-consistency-verification`（`skill_view(name='design-consistency-verification')` 加载完整操作指南）

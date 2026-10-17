# 巡检项统计运营系统 — 云端 Java 后端

> 本文件是给在该目录下工作的 AI 助手/新人的**上手说明**。
> 权威设计以 `docs/巡检统计数据库设计.md` 与 `docs/巡检统计运营看板设计文档.md` 为准，
> 本文件只描述**当前代码实际长什么样**，不重复设计细节。

## 技术栈

- Java 17 + Spring Boot 3.2（Web / JDBC / Validation）
- MyBatis 3.5（**只有注解式 SQL**，无 XML 映射文件）
- SQLite 3（默认 profile，零配置本地开发）/ PostgreSQL 12+（`postgres` profile）
- Lombok（DTO 的 getter/setter/builder）
- 无任何中间件依赖：没有 Redis、没有消息队列、没有缓存组件

## 实际的项目结构

```
inspect-stats-cloud/
├── pom.xml
├── config/
│   ├── checkstyle/checkstyle.xml          # 规范闸门①：命名/import/控制流/公共 API 文档
│   └── spotbugs/spotbugs-exclude.xml      # 规范闸门③：例外清单（每条都写了理由）
├── src/main/java/com/inspectstats/
│   ├── InspectStatsApplication.java       # 启动类（@EnableScheduling）
│   ├── common/                            # 跨层基础设施
│   │   ├── ApiResponse.java               # 统一响应信封 {code, message, data}
│   │   ├── PageResult.java                # 分页结果（内存分页，规避两库方言差异）
│   │   ├── DateRanges.java                # 时间边界与格式化（唯一的格式化器）
│   │   ├── Texts.java                     # 文本归一化：null 与空白串都算「没有值」
│   │   ├── RowValues.java                 # MyBatis Map 行取值 + 跨库 Number 处理
│   │   ├── ErrorCodes.java                # 统一错误码（1001/1004/2001/429/5000）
│   │   └── InspectVocabulary.java         # 落库领域取值（提交类型、占位状态、版本占位）
│   ├── controller/                        # 四个控制器，各自对应一组 REST 路径
│   │   ├── InspectIngestController.java   # POST /api/v1/inspect/report[/batch]
│   │   ├── InspectItemController.java     # GET  /api/v1/items[/recent]
│   │   ├── InspectStatsController.java    # GET  /api/v1/stats/{overview,ops-comparison,top-submitters}
│   │   └── QueryController.java           # POST /api/v1/query/execute（受限只读 SQL）
│   ├── service/
│   │   ├── InspectIngestService.java      # 上报入库：提交记录 + 占位巡检项 + 巡检项所属部门
│   │   ├── InspectItemService.java        # 明细查询（页签三/四）
│   │   ├── InspectStatsService.java       # 统计聚合（页签一/二）
│   │   ├── OpsReportService.java          # 运营报告自动统计（启动 + 每日）
│   │   ├── EmployeeSyncService.java       # 按工号补全员工资料 / 回查所在部门
│   │   ├── EmployeeInfoService.java       # 员工信息（含部门名称）的数据来源接口（**预留**）
│   │   ├── StubEmployeeInfoService.java   # 上述接口的占位实现：永远返回空
│   │   ├── InspectItemMasterService.java  # 内置巡检项目录刷新（默认关闭自动灌入）
│   │   └── QueryService.java              # SQL 安全校验 + 执行
│   ├── mapper/                            # 四个 Mapper，全部注解式 SQL
│   │   ├── InspectIngestMapper.java       # 提交记录、占位巡检项与所属部门
│   │   ├── InspectItemMapper.java         # 明细查询与各维度聚合
│   │   ├── EmployeeMapper.java            # 员工 UPSERT + 部门回查
│   │   └── OpReportMapper.java            # 运营报告读写
│   ├── dto/                               # 请求/响应对象（字段可空是有意为之）
│   └── exception/                         # BusinessException + GlobalExceptionHandler
├── src/main/resources/
│   ├── application.yml                    # 默认 profile：SQLite
│   ├── application-postgres.yml           # postgres profile
│   ├── schema.sql / schema-postgres.sql   # 幂等建表（每次启动重放）
│   ├── data-insp-demo*.sql                # 演示数据（**不会自动执行**）
│   └── inspect-item-master.sql            # 内置巡检项目录（当前为空）
└── src/test/java/com/inspectstats/        # 70 个测试，见下
```

## 代码规范（已固化进构建，不是靠自觉）

```bash
mvn verify          # 测试 + 三道闸门，提交前必跑
mvn spotless:apply  # 自动修格式（palantir-java-format，4 空格 / 120 列）
mvn test            # 只跑测试
```

1. **Spotless** — 格式。不要手工对齐，写完直接 `spotless:apply`。
2. **Checkstyle**（`config/checkstyle/checkstyle.xml`）—— 命名、import 卫生（禁止 `*` 导入）、
   控制流必须带花括号、空块必须写原因、switch 必须有 default、**public 成员必须有
   完整 Javadoc（@param / @return / @throws）**。两条已文档化的例外：SLF4J 的小写 `log`
   字段、Spring Boot 启动类的公开构造器。
3. **SpotBugs**（`config/spotbugs/spotbugs-exclude.xml`）—— effort Max / threshold Medium。
   例外清单里每条都要写清「排除了什么、为什么是误报、什么时候该删」。

风格约定：

- **Javadoc 写中文**，**运行日志写英文**（日志是给运维检索用的，统一英文关键词）。
- 空值一律用 `Optional` 表达，只在三个边界落回 `null`：DTO 字段（Jackson 契约）、
  MyBatis 参数（`<if test="x != null">` 不认 Optional）、record 组件。详见各类注释。
- 魔法值一律常量化：错误码走 `ErrorCodes`，落库取值走 `InspectVocabulary`。

## 双数据库可移植性（改 SQL 前必读）

同一套注解 SQL 要同时跑在 SQLite 与 PostgreSQL 上，因此**禁用**：

| 禁用 | 原因 | 替代写法 |
| --- | --- | --- |
| `AUTO_INCREMENT` / `IDENTITY` 混用 | 两库语法不同 | SQLite 用 `INTEGER PRIMARY KEY AUTOINCREMENT`，PG 用 `BIGSERIAL`（见两份 schema） |
| `::type`、`EXTRACT(...)`、`DATE_TRUNC` | PG 专有 | 时间截断用 `SUBSTR(CAST(col AS TEXT), 1, 10)`；季度折算放在 Java 侧 |
| `COMMENT ON` | SQLite 不支持 | 注释写在 schema 文件里 |
| 外键 | 设计上不用（便于单表清空/重灌） | 只做逻辑 JOIN，完整性由应用层保证 |
| 分页 `LIMIT/OFFSET` 方言 | 行为差异 | 内存分页（见 `PageResult`） |

`INSERT ... ON CONFLICT (...) DO UPDATE/DO NOTHING` 两库都支持（SQLite 3.24+ / PG 9.5+），可以放心用。

## 数据契约要点

- **上报只落一条 `insp_submit_record`**；员工资料与巡检项目录由后台任务维护，上报不负责建档。
  但上报会顺带做两件事：目录里没有该巡检项时补占位；把**上报人的部门**写成该巡检项的所属部门。
- 巡检项不在目录里时自动登记**占位记录**（`status = 'unregistered'`），否则看板明细看不到它。
- **没有部门维度表**：部门就是一个名称字段。`employee.dept_id` / `dept_name` 是员工所在部门；
  `insp_item.dept_id` / `dept_name` 是**巡检项自己的**所属部门（来源是上报人的部门，以最后一次上报为准）。
  页面上不展示一至六层的部门路径，查询里也没有 `JOIN department`。
- 接口里「巡检项的部门」是 `dept_id` / `dept_name`，「提交人部门」是 `emp_dept_name`，别混。
- 幂等靠 `insp_submit_record.remark` 存 `X-Request-ID`；重复上报返回同一 `track_id` 且
  `is_duplicate = true`。
- `op_report` 由 `OpsReportService` 自动统计；`target_user_count` 是业务目标，只能人工/外部导入，
  自动统计**不会覆盖**它。
- 时间列在 SQLite 里是 TEXT、在 PG 里是 TIMESTAMP，Java 侧统一按 `yyyy-MM-dd HH:mm:ss` 处理。

## 测试

```bash
mvn test    # 70 个用例
```

- `TextsTest` / `InspectIngestServiceTest` — 空值约定与结果对象不可变性（纯单元测试）
- `QueryServiceTest` — SQL 安全校验（纯单元测试，不需要 Spring 上下文）
- `InspectIngestControllerTest` / `InspectItemControllerTest` / `InspectStatsControllerTest` /
  `QueryControllerTest` — standalone MockMvc（注意：**不加载 SNAKE_CASE 配置**，
  所以 DTO 字段必须显式写 `@JsonProperty`）
- `MapperParameterBindingTest` — `@SpringBootTest` 跑在内存 SQLite 上，**真跑 SQL**
  （record 参数对象的绑定问题只有执行时才会暴露）
- `DataRetentionServiceTest` — 历史数据清理的边界
- `InspectStatsApplicationTests` — 上下文加载冒烟测试

## 切换数据库

```bash
java -jar inspect-stats-cloud.jar                              # 默认 SQLite
java -jar inspect-stats-cloud.jar --spring.profiles.active=postgres
SPRING_PROFILES_ACTIVE=postgres PGHOST=... PGDATABASE=inspect_stats PGUSER=app PGPASSWORD=... java -jar ...
```

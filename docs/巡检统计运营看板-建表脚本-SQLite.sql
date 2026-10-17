-- ============================================================================
-- 巡检统计运营看板 —— 建表脚本（SQLite 3）
-- ============================================================================
-- 版本：v3.0（去掉部门维度表：部门只作为名称字段挂在员工与巡检项上）
-- 内容：看板所需的 4 张表（DDL + 字段中文注释 + 索引）
-- 基线：SQLite 3.24+（UPSERT 语法下限；应用实际使用 3.35+ 的 JDBC 驱动）
-- 依据：docs/巡检统计数据库设计.md 第 2、3、5 章
-- 配套：docs/巡检统计运营看板-建表脚本-PostgreSQL.sql（同构的 PostgreSQL 版）
--
-- 表清单
--   employee            员工（提交人员信息，含 dept_id / dept_name 部门名称）
--   insp_item           巡检项主表（巡检项基本信息，含所属部门与 version_code 精确版本）
--   insp_submit_record  提交记录（上报接口的唯一入库目标）
--   op_report           运营对比分析报告（每期一行）
--
-- 说明
--   1. 本脚本与随应用发布的内置脚本 src/main/resources/schema.sql **结构完全一致**
--      （表、列、列顺序、约束、索引、默认值），仅有两处差异：
--        · 本脚本是**一次性交付脚本**，去掉了 IF NOT EXISTS —— 重复执行会因对象已存在而报错；
--          应用内置脚本用 IF NOT EXISTS，每次启动都会重放且是幂等的。
--          若需要可重复执行，把 CREATE TABLE / CREATE INDEX 后面的 IF NOT EXISTS 加回来即可。
--        · 本脚本为交付阅读加了逐列中文注释（SQLite 没有 COMMENT ON，只能用 -- 注释）。
--   2. 自增主键使用 INTEGER PRIMARY KEY AUTOINCREMENT（SQLite 唯一写法），
--      对应 PostgreSQL 版的 GENERATED ALWAYS AS IDENTITY。
--   3. **未声明任何外键约束**，与设计文档、应用内置 schema 一致；
--      表间关系只在注释里标注，完整性由应用层保证。核实：
--        PRAGMA foreign_key_list(<表名>);   -- 每张表都应返回 0 行
--   4. SQLite 无原生日期类型，时间列一律用 TEXT 存 'YYYY-MM-DD HH:MM:SS'；
--      双方言通用的日期截断写法是 SUBSTR(CAST(列 AS TEXT), 1, 10)，不能用 DATE()/EXTRACT()。
--   5. 布尔语义用 INTEGER 表达：1=是 / 0=否（is_push、is_active）。
--   6. **没有部门维度表**：部门就是一个名称字段。员工身上的部门是 employee.dept_name；
--      巡检项身上的部门是巡检项自己的属性（insp_item.dept_id / dept_name），
--      取「最后一次上报人的部门」。页面上不再展示一至六层的部门路径。
--      老库迁移见 docs/数据库迁移-去掉部门表.sql。
-- ============================================================================


-- ============================================================================
-- 1. employee —— 员工（提交人员信息）
--    数据来源：EmployeeInfoService 按工号补全（默认实现为预留桩，返回空、不报错）
-- ============================================================================
CREATE TABLE employee (
    emp_no       TEXT NOT NULL,               -- 工号（主键）
    emp_name     TEXT NOT NULL,               -- 姓名
    dept_id      TEXT,                        -- 所在部门编码
    dept_name    TEXT,                        -- 所在部门名称；看板「提交人部门」直接取本列
    email        TEXT,                         -- 邮箱
    status       TEXT,                         -- 在职状态，如 active
    created_time TEXT,                         -- 创建时间
    CONSTRAINT pk_employee PRIMARY KEY (emp_no)
);

CREATE INDEX idx_employee_dept      ON employee (dept_id);      -- 按部门过滤
CREATE INDEX idx_employee_dept_name ON employee (dept_name);    -- 按部门名称分组/过滤


-- ============================================================================
-- 2. insp_item —— 巡检项主表（巡检项基本信息）
--    数据来源：内置巡检项目录（inspect-item-master.sql，默认 auto-load=false）
--              + 上报未知巡检项时的占位登记（status='unregistered'）
--    所属部门是**巡检项自己的属性**，来源是上报人的部门：以最后一次上报为准
-- ============================================================================
CREATE TABLE insp_item (
    item_id            TEXT    NOT NULL,      -- 检查项ID（主键），如 INS-WL-0012
    dept_id            TEXT,                  -- 所属部门编码（取上报人的部门）
    dept_name          TEXT,                  -- 所属部门名称；留空归「未分类」
    item_name_cn       TEXT    NOT NULL,      -- 检查项名称(中文)
    item_name_en       TEXT,                  -- 检查项名称(英文)
    check_category     TEXT,                  -- 检查分类（大类），如 网络质量/可靠性/性能/安全
    item_category      TEXT,                  -- 检查项分类（子类），如 覆盖类/链路类
    version_range      TEXT,                  -- 版本范围，如 V200R002-V220R001；上报报文不携带，人工维护
    version_code       TEXT,                  -- 最近一次上报使用的精确模板版本，如 V200R002；「对应巡检项版本」分布图来源
    product_model      TEXT,                  -- 适用产品型号
    product_type       TEXT,                  -- 产品类型：分布式/闪存/超融合/数据保护
    omrp_link          TEXT,                  -- OMRP 链接
    is_push            INTEGER NOT NULL DEFAULT 0,   -- 是否推送：1=推送，0=非推送
    onnet_cost_seconds REAL,                  -- 巡检项现网耗时（秒）
    code_lines         INTEGER NOT NULL DEFAULT 0,   -- 巡检项代码行数（当前主版本）
    is_active          INTEGER NOT NULL DEFAULT 1,   -- 是否活跃：1=活跃，0=非活跃
    status             TEXT,                  -- 状态：active / deprecated / unregistered（占位待补全）
    created_time       TEXT,                  -- 创建时间
    updated_time       TEXT,                  -- 更新时间
    CONSTRAINT pk_insp_item PRIMARY KEY (item_id)
);

CREATE INDEX idx_item_dept         ON insp_item (dept_id);          -- 所属部门过滤
CREATE INDEX idx_item_category     ON insp_item (check_category);   -- 检查分类统计
CREATE INDEX idx_item_active       ON insp_item (is_active);        -- 活跃巡检项数目
CREATE INDEX idx_item_product_type ON insp_item (product_type);     -- 看板顶部产品类型筛选
CREATE INDEX idx_item_version_code ON insp_item (version_code);     -- 版本分布分组


-- ============================================================================
-- 3. insp_submit_record —— 提交记录（上报接口的唯一入库目标）
--    上报报文携带的字段就落在这张表；员工资料与巡检项资料由后台任务另行维护
-- ============================================================================
CREATE TABLE insp_submit_record (
    submit_id    INTEGER PRIMARY KEY AUTOINCREMENT,  -- 自增主键
    item_id      TEXT NOT NULL,                      -- 巡检项ID，关联 insp_item.item_id（上报报文携带）
    emp_no       TEXT NOT NULL,                      -- 提交人工号，关联 employee.emp_no（上报报文携带）
    omrp_link    TEXT,                               -- OMRP 链接，按上报原值留痕
    version_code TEXT,                               -- 提交时的模板版本（报文 template_version）；缺省写占位值 unknown
    submit_type  TEXT,                               -- 提交类型：该巡检项首次提交记「新增」，之后记「更新」
    submit_time  TEXT NOT NULL,                      -- 提交时间；每日更新/季度统计/最新更新均按本列聚合
    remark       TEXT                                -- 备注，写入 X-Request-ID 用于幂等判重
);

-- (item_id, submit_time) 复合索引用于「取每个巡检项的最新一条提交」这一高频查询
CREATE INDEX idx_submit_item_time ON insp_submit_record (item_id, submit_time);
CREATE INDEX idx_submit_emp       ON insp_submit_record (emp_no);
CREATE INDEX idx_submit_time      ON insp_submit_record (submit_time);


-- ============================================================================
-- 4. op_report —— 运营对比分析报告（每期一行）
--    由 OpsReportService 按提交记录自动统计写入，不需要人工录入
-- ============================================================================
CREATE TABLE op_report (
    report_id           INTEGER PRIMARY KEY AUTOINCREMENT,  -- 自增主键
    stat_period         TEXT    NOT NULL UNIQUE,            -- 统计期间，形如 2026-Q3；唯一，用于取本期与上期做环比
    target_user_count   INTEGER,                            -- 目标人数；业务目标、推不出来，可空；有值时覆盖率自动计算
    covered_user_count  INTEGER NOT NULL,                   -- 覆盖人数 = 当季去重提交人数
    coverage_rate       REAL,                               -- 覆盖率（%）= 覆盖人数 / 目标人数；分母为空则留空
    week_active_count   INTEGER,                            -- 周活跃（人）= 最近 7 天去重活跃人数
    usage_freq          REAL,                               -- 使用频次（次/人/周）= 近 7 天提交次数 / 近 7 天活跃人数
    created_time        TEXT                                -- 本次统计时间
);


-- ============================================================================
-- 附一：结构校验（执行后逐条核对）
-- ============================================================================
-- 表清单：应为 4 张，且不含 V1 遗留表（inspect_generation_records / insp_module /
--         insp_item_version / department 等）
--   SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name;
--
-- 索引清单：应为 10 个
--   SELECT name FROM sqlite_master WHERE type='index' AND name NOT LIKE 'sqlite_%' ORDER BY name;
--
-- 逐表列结构（列名 / 类型 / 非空 / 默认值 / 是否主键）
--   PRAGMA table_info(employee);            -- 7 列
--   PRAGMA table_info(insp_item);           -- 19 列
--   PRAGMA table_info(insp_submit_record);  -- 8 列
--   PRAGMA table_info(op_report);           -- 8 列
--
-- 外键：4 张表都应返回 0 行（本设计不使用外键）
--   PRAGMA foreign_key_list(insp_submit_record);
--
-- 建表 SQL 原文（可核对约束与自增写法）
--   SELECT sql FROM sqlite_master WHERE type='table' ORDER BY name;


-- ============================================================================
-- 附二：清理脚本（重建时按依赖倒序执行；默认注释，请确认后再放开）
-- ============================================================================
-- DROP TABLE IF EXISTS insp_submit_record;
-- DROP TABLE IF EXISTS op_report;
-- DROP TABLE IF EXISTS insp_item;
-- DROP TABLE IF EXISTS employee;
-- VACUUM;

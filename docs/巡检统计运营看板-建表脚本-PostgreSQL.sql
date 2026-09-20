-- ============================================================================
-- 巡检统计运营看板 —— 建表脚本（PostgreSQL）
-- ============================================================================
-- 内容：看板所需的 7 张表（DDL + 字段中文注释 + 索引）
-- 基线：PostgreSQL 12+
-- 依据：docs/巡检统计数据库设计.md 第 2、3 章
--
-- 表清单
--   insp_module         模块 / 产品领域维度
--   department          部门维度（树形，一至六层）
--   employee            员工（提交人员信息）
--   insp_item           巡检项主表（巡检项基本信息）
--   insp_item_version   巡检项版本
--   insp_submit_record  提交记录
--   op_report           运营对比分析报告
--
-- 说明
--   1. 本脚本为一次性建库交付脚本，**非幂等**：重复执行会因对象已存在而报错。
--      如需重复执行，请自行加 IF NOT EXISTS，或先执行文末注释掉的清理语句。
--   2. 自增主键使用 GENERATED ALWAYS AS IDENTITY（PG 10+ 标准写法）。
--      应用内置的 schema-postgres.sql 用 BIGSERIAL 表达同样的语义，两者对应用
--      完全等价（应用从不显式写入主键），二者取其一即可。
--   3. 未声明外键约束，与设计文档及应用内置 schema 保持一致；
--      表间关系在对应列的注释中标注。
--   4. 时间列统一使用 TIMESTAMP（不含时区）。若需跨时区部署建议改为 TIMESTAMPTZ。
-- ============================================================================


-- ============================================================================
-- 1. insp_module —— 模块 / 产品领域维度
-- ============================================================================
CREATE TABLE insp_module (
    module_code  VARCHAR(32) NOT NULL,
    module_name  VARCHAR(64) NOT NULL,
    domain_code  VARCHAR(32),
    domain_name  VARCHAR(64),
    CONSTRAINT pk_insp_module PRIMARY KEY (module_code)
);

COMMENT ON TABLE  insp_module IS '模块/产品领域维度表';
COMMENT ON COLUMN insp_module.module_code IS '模块编码（主键）';
COMMENT ON COLUMN insp_module.module_name IS '模块名称，如「无线网络」「核心网」';
COMMENT ON COLUMN insp_module.domain_code IS '产品领域编码';
COMMENT ON COLUMN insp_module.domain_name IS '产品领域名称，如「网络产品线」';

CREATE INDEX idx_insp_module_domain ON insp_module (domain_code);


-- ============================================================================
-- 2. department —— 部门维度（树形，一至六层）
-- ============================================================================
CREATE TABLE department (
    dept_id    VARCHAR(32)  NOT NULL,
    parent_id  VARCHAR(32),
    dept_name  VARCHAR(128) NOT NULL,
    dept_level SMALLINT     NOT NULL,
    CONSTRAINT pk_department PRIMARY KEY (dept_id)
);

COMMENT ON TABLE  department IS '部门维度表（树形，一至六层）';
COMMENT ON COLUMN department.dept_id IS '部门编码（主键）';
COMMENT ON COLUMN department.parent_id IS '上级部门编码；根节点为 NULL';
COMMENT ON COLUMN department.dept_name IS '部门名称';
COMMENT ON COLUMN department.dept_level IS '层级：1=一层部门 … 6=六层部门';

CREATE INDEX idx_department_parent ON department (parent_id);
CREATE INDEX idx_department_level  ON department (dept_level);


-- ============================================================================
-- 3. employee —— 员工（提交人员信息）
-- ============================================================================
CREATE TABLE employee (
    emp_no       VARCHAR(32)  NOT NULL,
    emp_name     VARCHAR(64)  NOT NULL,
    dept_id      VARCHAR(32),
    email        VARCHAR(128),
    status       VARCHAR(16),
    created_time TIMESTAMP,
    CONSTRAINT pk_employee PRIMARY KEY (emp_no)
);

COMMENT ON TABLE  employee IS '员工表（提交人员信息）';
COMMENT ON COLUMN employee.emp_no IS '工号（主键）';
COMMENT ON COLUMN employee.emp_name IS '姓名';
COMMENT ON COLUMN employee.dept_id IS '当前所属部门（叶子节点），关联 department.dept_id';
COMMENT ON COLUMN employee.email IS '邮箱';
COMMENT ON COLUMN employee.status IS '在职状态，如 active';
COMMENT ON COLUMN employee.created_time IS '创建时间';

CREATE INDEX idx_employee_dept ON employee (dept_id);


-- ============================================================================
-- 4. insp_item —— 巡检项主表（巡检项基本信息）
-- ============================================================================
CREATE TABLE insp_item (
    item_id            VARCHAR(32)  NOT NULL,
    module_code        VARCHAR(32),
    item_name_cn       VARCHAR(255) NOT NULL,
    item_name_en       VARCHAR(255),
    check_category     VARCHAR(64),
    item_category      VARCHAR(64),
    version_range      VARCHAR(128),
    product_model      VARCHAR(128),
    product_type       VARCHAR(32),
    omrp_link          VARCHAR(255),
    is_push            SMALLINT     NOT NULL DEFAULT 0,
    onnet_cost_seconds NUMERIC(6,2),
    code_lines         INTEGER      NOT NULL DEFAULT 0,
    is_active          SMALLINT     NOT NULL DEFAULT 1,
    status             VARCHAR(16),
    created_time       TIMESTAMP,
    updated_time       TIMESTAMP,
    CONSTRAINT pk_insp_item PRIMARY KEY (item_id)
);

COMMENT ON TABLE  insp_item IS '巡检项主表（巡检项基本信息）';
COMMENT ON COLUMN insp_item.item_id IS '检查项ID（主键），如 INS-WL-0012';
COMMENT ON COLUMN insp_item.module_code IS '所属模块，关联 insp_module.module_code';
COMMENT ON COLUMN insp_item.item_name_cn IS '检查项名称(中文)';
COMMENT ON COLUMN insp_item.item_name_en IS '检查项名称(英文)';
COMMENT ON COLUMN insp_item.check_category IS '检查分类（大类），如 网络质量/可靠性/性能/安全';
COMMENT ON COLUMN insp_item.item_category IS '检查项分类（子类），如 覆盖类/链路类';
COMMENT ON COLUMN insp_item.version_range IS '版本范围，如 V200R002-V220R001 或 V210R001+';
COMMENT ON COLUMN insp_item.product_model IS '适用产品型号';
COMMENT ON COLUMN insp_item.product_type IS '产品类型：分布式/闪存/超融合/数据保护';
COMMENT ON COLUMN insp_item.omrp_link IS 'OMRP 链接';
COMMENT ON COLUMN insp_item.is_push IS '是否推送：1=推送，0=非推送';
COMMENT ON COLUMN insp_item.onnet_cost_seconds IS '巡检项现网耗时（秒）';
COMMENT ON COLUMN insp_item.code_lines IS '巡检项代码行数（当前主版本）';
COMMENT ON COLUMN insp_item.is_active IS '是否活跃：1=活跃，0=非活跃';
COMMENT ON COLUMN insp_item.status IS '状态，如 active / deprecated';
COMMENT ON COLUMN insp_item.created_time IS '创建时间';
COMMENT ON COLUMN insp_item.updated_time IS '更新时间';

CREATE INDEX idx_item_module       ON insp_item (module_code);
CREATE INDEX idx_item_category     ON insp_item (check_category);
CREATE INDEX idx_item_active       ON insp_item (is_active);
CREATE INDEX idx_item_product_type ON insp_item (product_type);


-- ============================================================================
-- 5. insp_item_version —— 巡检项版本
-- ============================================================================
CREATE TABLE insp_item_version (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY,
    item_id            VARCHAR(32) NOT NULL,
    version_code       VARCHAR(64) NOT NULL,
    code_lines         INTEGER     NOT NULL DEFAULT 0,
    onnet_cost_seconds NUMERIC(6,2),
    effective_time     TIMESTAMP,
    created_time       TIMESTAMP,
    CONSTRAINT pk_insp_item_version PRIMARY KEY (id),
    CONSTRAINT uk_item_version UNIQUE (item_id, version_code)
);

COMMENT ON TABLE  insp_item_version IS '巡检项版本表';
COMMENT ON COLUMN insp_item_version.id IS '自增主键';
COMMENT ON COLUMN insp_item_version.item_id IS '巡检项ID，关联 insp_item.item_id';
COMMENT ON COLUMN insp_item_version.version_code IS '对应巡检项版本，如 V200R002';
COMMENT ON COLUMN insp_item_version.code_lines IS '该版本代码行数';
COMMENT ON COLUMN insp_item_version.onnet_cost_seconds IS '该版本现网耗时（秒）';
COMMENT ON COLUMN insp_item_version.effective_time IS '生效时间';
COMMENT ON COLUMN insp_item_version.created_time IS '录入时间';

CREATE INDEX idx_version_item ON insp_item_version (item_id);
CREATE INDEX idx_version_code ON insp_item_version (version_code);


-- ============================================================================
-- 6. insp_submit_record —— 提交记录
-- ============================================================================
CREATE TABLE insp_submit_record (
    submit_id    BIGINT GENERATED ALWAYS AS IDENTITY,
    item_id      VARCHAR(32) NOT NULL,
    emp_no       VARCHAR(32) NOT NULL,
    version_code VARCHAR(64),
    submit_type  VARCHAR(16),
    submit_time  TIMESTAMP   NOT NULL,
    remark       VARCHAR(255),
    CONSTRAINT pk_insp_submit_record PRIMARY KEY (submit_id)
);

COMMENT ON TABLE  insp_submit_record IS '巡检项提交记录表';
COMMENT ON COLUMN insp_submit_record.submit_id IS '自增主键';
COMMENT ON COLUMN insp_submit_record.item_id IS '巡检项ID，关联 insp_item.item_id';
COMMENT ON COLUMN insp_submit_record.emp_no IS '提交人工号，关联 employee.emp_no';
COMMENT ON COLUMN insp_submit_record.version_code IS '提交时对应版本';
COMMENT ON COLUMN insp_submit_record.submit_type IS '提交类型：新增 / 更新';
COMMENT ON COLUMN insp_submit_record.submit_time IS '提交时间；「每日更新」「季度统计」「最新更新的巡检项」均按本列聚合';
COMMENT ON COLUMN insp_submit_record.remark IS '备注';

-- (item_id, submit_time) 复合索引用于「取每个巡检项的最新一条提交」这一高频查询
CREATE INDEX idx_submit_item_time ON insp_submit_record (item_id, submit_time);
CREATE INDEX idx_submit_emp       ON insp_submit_record (emp_no);
CREATE INDEX idx_submit_time      ON insp_submit_record (submit_time);


-- ============================================================================
-- 7. op_report —— 运营对比分析报告
-- ============================================================================
CREATE TABLE op_report (
    report_id           BIGINT GENERATED ALWAYS AS IDENTITY,
    stat_period         VARCHAR(16) NOT NULL,
    target_user_count   INTEGER     NOT NULL,
    covered_user_count  INTEGER     NOT NULL,
    coverage_rate       NUMERIC(6,2),
    week_active_count   INTEGER,
    usage_freq          NUMERIC(6,2),
    cumulative_feedback INTEGER,
    closure_rate        NUMERIC(6,2),
    created_time        TIMESTAMP,
    CONSTRAINT pk_op_report PRIMARY KEY (report_id),
    CONSTRAINT uk_op_report_period UNIQUE (stat_period)
);

COMMENT ON TABLE  op_report IS '运营对比分析报告表（每期一行）';
COMMENT ON COLUMN op_report.report_id IS '自增主键';
COMMENT ON COLUMN op_report.stat_period IS '统计期间，形如 2026-Q3；唯一，用于取本期与上期做环比';
COMMENT ON COLUMN op_report.target_user_count IS '目标人数';
COMMENT ON COLUMN op_report.covered_user_count IS '覆盖人数';
COMMENT ON COLUMN op_report.coverage_rate IS '覆盖率（%）= 覆盖人数 / 目标人数';
COMMENT ON COLUMN op_report.week_active_count IS '周活跃（人）：最近 7 天去重活跃人数';
COMMENT ON COLUMN op_report.usage_freq IS '使用频次（次/人/周）= 活跃人次 / 周活跃人数';
COMMENT ON COLUMN op_report.cumulative_feedback IS '累计反馈（条）';
COMMENT ON COLUMN op_report.closure_rate IS '闭环率（%）= 闭环反馈数 / 累计反馈数';
COMMENT ON COLUMN op_report.created_time IS '生成时间';


-- ============================================================================
-- 附：清理脚本（如需重建，按依赖倒序执行；默认注释，请确认后再放开）
-- ============================================================================
-- DROP TABLE IF EXISTS insp_submit_record;
-- DROP TABLE IF EXISTS insp_item_version;
-- DROP TABLE IF EXISTS op_report;
-- DROP TABLE IF EXISTS insp_item;
-- DROP TABLE IF EXISTS employee;
-- DROP TABLE IF EXISTS department;
-- DROP TABLE IF EXISTS insp_module;

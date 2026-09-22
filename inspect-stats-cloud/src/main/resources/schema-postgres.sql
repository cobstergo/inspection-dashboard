-- ============================================================
-- 巡检项统计运营系统 - 数据库建表脚本 (PostgreSQL)
-- 版本: v2.0
-- 数据库: PostgreSQL 12+
-- ============================================================

-- 先手动创建数据库: CREATE DATABASE inspect_stats ENCODING 'UTF8';

-- ============================================================
-- 巡检项统计运营看板 - 巡检项数据模型 (PostgreSQL 12+)
-- 依据 docs/巡检统计数据库设计.md，支撑 4 个页签的统计与明细查询
-- ============================================================

-- ============================================================
-- 6.2.1 模块 / 产品领域维度
-- ============================================================
CREATE TABLE IF NOT EXISTS insp_module (
    module_code  VARCHAR(32) NOT NULL,
    module_name  VARCHAR(64) NOT NULL,
    domain_code  VARCHAR(32),
    domain_name  VARCHAR(64),
    CONSTRAINT pk_insp_module PRIMARY KEY (module_code)
);

CREATE INDEX IF NOT EXISTS idx_insp_module_domain ON insp_module (domain_code);

-- ============================================================
-- 6.2.2 部门维度表（树形，一至六层）
-- ============================================================
CREATE TABLE IF NOT EXISTS department (
    dept_id    VARCHAR(32)  NOT NULL,
    parent_id  VARCHAR(32),
    dept_name  VARCHAR(128) NOT NULL,
    dept_level SMALLINT     NOT NULL,
    CONSTRAINT pk_department PRIMARY KEY (dept_id)
);

CREATE INDEX IF NOT EXISTS idx_department_parent ON department (parent_id);
CREATE INDEX IF NOT EXISTS idx_department_level ON department (dept_level);

-- ============================================================
-- 6.2.3 员工表（提交人员信息）
-- ============================================================
CREATE TABLE IF NOT EXISTS employee (
    emp_no       VARCHAR(32)  NOT NULL,
    emp_name     VARCHAR(64)  NOT NULL,
    dept_id      VARCHAR(32),
    email        VARCHAR(128),
    status       VARCHAR(16),
    created_time TIMESTAMP,
    CONSTRAINT pk_employee PRIMARY KEY (emp_no)
);

CREATE INDEX IF NOT EXISTS idx_employee_dept ON employee (dept_id);

-- ============================================================
-- 6.2.4 巡检项主表（巡检项基本信息）
-- ============================================================
CREATE TABLE IF NOT EXISTS insp_item (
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

CREATE INDEX IF NOT EXISTS idx_item_module       ON insp_item (module_code);
CREATE INDEX IF NOT EXISTS idx_item_category     ON insp_item (check_category);
CREATE INDEX IF NOT EXISTS idx_item_active       ON insp_item (is_active);
CREATE INDEX IF NOT EXISTS idx_item_product_type ON insp_item (product_type);

-- ============================================================
-- 6.2.5 巡检项版本表
-- ============================================================
CREATE TABLE IF NOT EXISTS insp_item_version (
    id                 BIGSERIAL PRIMARY KEY,
    item_id            VARCHAR(32)  NOT NULL,
    version_code       VARCHAR(64)  NOT NULL,
    code_lines         INTEGER      NOT NULL DEFAULT 0,
    onnet_cost_seconds NUMERIC(6,2),
    effective_time     TIMESTAMP,
    created_time       TIMESTAMP,
    CONSTRAINT uk_item_version UNIQUE (item_id, version_code)
);

CREATE INDEX IF NOT EXISTS idx_version_item ON insp_item_version (item_id);
CREATE INDEX IF NOT EXISTS idx_version_code ON insp_item_version (version_code);

-- ============================================================
-- 6.2.6 提交记录表
-- ============================================================
CREATE TABLE IF NOT EXISTS insp_submit_record (
    submit_id    BIGSERIAL PRIMARY KEY,
    item_id      VARCHAR(32) NOT NULL,
    emp_no       VARCHAR(32) NOT NULL,
    version_code VARCHAR(64),
    submit_type  VARCHAR(16),
    submit_time  TIMESTAMP   NOT NULL,
    remark       VARCHAR(255)
);

CREATE INDEX IF NOT EXISTS idx_submit_item_time ON insp_submit_record (item_id, submit_time);
CREATE INDEX IF NOT EXISTS idx_submit_emp       ON insp_submit_record (emp_no);
CREATE INDEX IF NOT EXISTS idx_submit_time      ON insp_submit_record (submit_time);

-- ============================================================
-- 6.2.7 运营对比分析报告表
-- ============================================================
CREATE TABLE IF NOT EXISTS op_report (
    report_id           BIGSERIAL PRIMARY KEY,
    stat_period         VARCHAR(16) NOT NULL UNIQUE,
    target_user_count   INTEGER     NOT NULL,
    covered_user_count  INTEGER     NOT NULL,
    coverage_rate       NUMERIC(6,2),
    week_active_count   INTEGER,
    usage_freq          NUMERIC(6,2),
    cumulative_feedback INTEGER,
    closure_rate        NUMERIC(6,2),
    created_time        TIMESTAMP
);

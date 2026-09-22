-- ============================================================
-- 巡检项统计运营系统 - 数据库建表脚本 (SQLite3)
-- 版本: v2.0
-- 数据库: SQLite 3
-- ============================================================

-- ============================================================
-- 6.1.1 主表：巡检生成记录
-- ============================================================
CREATE TABLE IF NOT EXISTS inspect_generation_records (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    track_id        TEXT    NOT NULL UNIQUE,
    inspect_id      TEXT    NOT NULL,
    request_id      TEXT    NOT NULL UNIQUE,

    -- 用户信息
    user_id         TEXT    NOT NULL,
    user_name       TEXT,
    team            TEXT,
    department      TEXT    NOT NULL,
    pdu             TEXT    NOT NULL,

    -- 巡检项信息
    inspect_type    TEXT    NOT NULL,
    inspect_target  TEXT    NOT NULL,
    target_friendly_name TEXT,
    category        TEXT    NOT NULL,
    omrp_address    TEXT    NOT NULL,
    responsibility_area TEXT NOT NULL,
    parameters      TEXT,

    -- 生成元信息
    template_name   TEXT,
    template_version TEXT,
    cli_version     TEXT,

    -- 来源信息
    client_id       TEXT    NOT NULL,
    source_ip       TEXT,
    hostname        TEXT,

    -- 代码产出
    code_lines      INTEGER NOT NULL DEFAULT 0,

    -- 时间 (ISO 8601 TEXT)
    generated_at    TEXT    NOT NULL,
    recorded_at     TEXT    NOT NULL DEFAULT (datetime('now'))
);

CREATE INDEX IF NOT EXISTS idx_igr_user_id ON inspect_generation_records (user_id);
CREATE INDEX IF NOT EXISTS idx_igr_team ON inspect_generation_records (team);
CREATE INDEX IF NOT EXISTS idx_igr_department ON inspect_generation_records (department);
CREATE INDEX IF NOT EXISTS idx_igr_pdu ON inspect_generation_records (pdu);
CREATE INDEX IF NOT EXISTS idx_igr_inspect_type ON inspect_generation_records (inspect_type);
CREATE INDEX IF NOT EXISTS idx_igr_category ON inspect_generation_records (category);
CREATE INDEX IF NOT EXISTS idx_igr_omrp_address ON inspect_generation_records (omrp_address);
CREATE INDEX IF NOT EXISTS idx_igr_responsibility_area ON inspect_generation_records (responsibility_area);
CREATE INDEX IF NOT EXISTS idx_igr_generated_at ON inspect_generation_records (generated_at);
CREATE INDEX IF NOT EXISTS idx_igr_team_generated ON inspect_generation_records (team, generated_at);
CREATE INDEX IF NOT EXISTS idx_igr_user_generated ON inspect_generation_records (user_id, generated_at);
CREATE INDEX IF NOT EXISTS idx_igr_omrp_generated ON inspect_generation_records (omrp_address, generated_at);
CREATE INDEX IF NOT EXISTS idx_igr_dept_pdu ON inspect_generation_records (department, pdu);

-- ============================================================
-- 巡检项统计运营看板 - 巡检项数据模型 (SQLite3)
-- 依据 docs/巡检统计数据库设计.md，支撑 4 个页签的统计与明细查询
-- ============================================================

-- ============================================================
-- 6.2.1 模块 / 产品领域维度
-- ============================================================
CREATE TABLE IF NOT EXISTS insp_module (
    module_code  TEXT NOT NULL,
    module_name  TEXT NOT NULL,
    domain_code  TEXT,
    domain_name  TEXT,
    CONSTRAINT pk_insp_module PRIMARY KEY (module_code)
);

CREATE INDEX IF NOT EXISTS idx_insp_module_domain ON insp_module (domain_code);

-- ============================================================
-- 6.2.2 部门维度表（树形，一至六层）
-- ============================================================
CREATE TABLE IF NOT EXISTS department (
    dept_id    TEXT    NOT NULL,
    parent_id  TEXT,
    dept_name  TEXT    NOT NULL,
    dept_level INTEGER NOT NULL,
    CONSTRAINT pk_department PRIMARY KEY (dept_id)
);

CREATE INDEX IF NOT EXISTS idx_department_parent ON department (parent_id);
CREATE INDEX IF NOT EXISTS idx_department_level ON department (dept_level);

-- ============================================================
-- 6.2.3 员工表（提交人员信息）
-- ============================================================
CREATE TABLE IF NOT EXISTS employee (
    emp_no       TEXT NOT NULL,
    emp_name     TEXT NOT NULL,
    dept_id      TEXT,
    email        TEXT,
    status       TEXT,
    created_time TEXT,
    CONSTRAINT pk_employee PRIMARY KEY (emp_no)
);

CREATE INDEX IF NOT EXISTS idx_employee_dept ON employee (dept_id);

-- ============================================================
-- 6.2.4 巡检项主表（巡检项基本信息）
-- ============================================================
CREATE TABLE IF NOT EXISTS insp_item (
    item_id            TEXT    NOT NULL,
    module_code        TEXT,
    item_name_cn       TEXT    NOT NULL,
    item_name_en       TEXT,
    check_category     TEXT,
    item_category      TEXT,
    version_range      TEXT,
    product_model      TEXT,
    product_type       TEXT,
    omrp_link          TEXT,
    is_push            INTEGER NOT NULL DEFAULT 0,
    onnet_cost_seconds REAL,
    code_lines         INTEGER NOT NULL DEFAULT 0,
    is_active          INTEGER NOT NULL DEFAULT 1,
    status             TEXT,
    created_time       TEXT,
    updated_time       TEXT,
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
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    item_id            TEXT    NOT NULL,
    version_code       TEXT    NOT NULL,
    code_lines         INTEGER NOT NULL DEFAULT 0,
    onnet_cost_seconds REAL,
    effective_time     TEXT,
    created_time       TEXT,
    CONSTRAINT uk_item_version UNIQUE (item_id, version_code)
);

CREATE INDEX IF NOT EXISTS idx_version_item ON insp_item_version (item_id);
CREATE INDEX IF NOT EXISTS idx_version_code ON insp_item_version (version_code);

-- ============================================================
-- 6.2.6 提交记录表
-- ============================================================
CREATE TABLE IF NOT EXISTS insp_submit_record (
    submit_id    INTEGER PRIMARY KEY AUTOINCREMENT,
    item_id      TEXT NOT NULL,
    emp_no       TEXT NOT NULL,
    version_code TEXT,
    submit_type  TEXT,
    submit_time  TEXT NOT NULL,
    remark       TEXT
);

CREATE INDEX IF NOT EXISTS idx_submit_item_time ON insp_submit_record (item_id, submit_time);
CREATE INDEX IF NOT EXISTS idx_submit_emp       ON insp_submit_record (emp_no);
CREATE INDEX IF NOT EXISTS idx_submit_time      ON insp_submit_record (submit_time);

-- ============================================================
-- 6.2.7 运营对比分析报告表
-- ============================================================
CREATE TABLE IF NOT EXISTS op_report (
    report_id           INTEGER PRIMARY KEY AUTOINCREMENT,
    stat_period         TEXT NOT NULL UNIQUE,
    target_user_count   INTEGER NOT NULL,
    covered_user_count  INTEGER NOT NULL,
    coverage_rate       REAL,
    week_active_count   INTEGER,
    usage_freq          REAL,
    cumulative_feedback INTEGER,
    closure_rate        REAL,
    created_time        TEXT
);

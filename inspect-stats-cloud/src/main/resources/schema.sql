-- ============================================================
-- 巡检项统计运营系统 - 数据库建表脚本 (SQLite3)
-- 版本: v3.0
-- 数据库: SQLite 3
-- ============================================================

-- ============================================================
-- 巡检项统计运营看板 - 巡检项数据模型 (SQLite3)
-- 依据 docs/巡检统计数据库设计.md，支撑 4 个页签的统计与明细查询
--
-- 共 4 张表 / 10 个索引。**没有部门维度表**：
--   · 员工身上的部门是一个名称字段（employee.dept_name），不再展开成树
--   · 巡检项身上的所属部门是巡检项自己的属性（dept_id + dept_name）
--   · 页面上不展示五/六层部门路径
-- ============================================================

-- ============================================================
-- 6.2.1 员工表（提交人员信息）
-- dept_name 是该员工的部门名称，看板上的「提交人部门」直接取它
-- ============================================================
CREATE TABLE IF NOT EXISTS employee (
    emp_no       TEXT NOT NULL,
    emp_name     TEXT NOT NULL,
    dept_id      TEXT,
    dept_name    TEXT,
    email        TEXT,
    status       TEXT,
    created_time TEXT,
    CONSTRAINT pk_employee PRIMARY KEY (emp_no)
);

CREATE INDEX IF NOT EXISTS idx_employee_dept      ON employee (dept_id);
CREATE INDEX IF NOT EXISTS idx_employee_dept_name ON employee (dept_name);

-- ============================================================
-- 6.2.2 巡检项主表（巡检项基本信息）
-- 所属部门是巡检项自己的属性：dept_id 为部门编码，dept_name 为部门名称。
-- 数据来源是**上报人到该巡检项的上报**：以最后一次上报人的部门为准。
-- ============================================================
CREATE TABLE IF NOT EXISTS insp_item (
    item_id            TEXT    NOT NULL,
    dept_id            TEXT,
    dept_name          TEXT,
    item_name_cn       TEXT    NOT NULL,
    item_name_en       TEXT,
    check_category     TEXT,
    item_category      TEXT,
    version_range      TEXT,
    version_code       TEXT,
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

CREATE INDEX IF NOT EXISTS idx_item_dept         ON insp_item (dept_id);
CREATE INDEX IF NOT EXISTS idx_item_category     ON insp_item (check_category);
CREATE INDEX IF NOT EXISTS idx_item_active       ON insp_item (is_active);
CREATE INDEX IF NOT EXISTS idx_item_product_type ON insp_item (product_type);
CREATE INDEX IF NOT EXISTS idx_item_version_code ON insp_item (version_code);

-- ============================================================
-- 6.2.3 提交记录表
-- 上报接口的**唯一**入库目标；员工资料由 EmployeeSyncService（按工号补全）维护
-- ============================================================
CREATE TABLE IF NOT EXISTS insp_submit_record (
    submit_id    INTEGER PRIMARY KEY AUTOINCREMENT,
    item_id      TEXT NOT NULL,
    emp_no       TEXT NOT NULL,
    omrp_link    TEXT,
    version_code TEXT,
    submit_type  TEXT,
    submit_time  TEXT NOT NULL,
    remark       TEXT
);

CREATE INDEX IF NOT EXISTS idx_submit_item_time ON insp_submit_record (item_id, submit_time);
CREATE INDEX IF NOT EXISTS idx_submit_emp       ON insp_submit_record (emp_no);
CREATE INDEX IF NOT EXISTS idx_submit_time      ON insp_submit_record (submit_time);

-- ============================================================
-- 6.2.4 运营对比分析报告表
-- 由 OpsReportService 按提交记录自动统计写入；
-- target_user_count 是业务目标、推不出来，留空（覆盖率由它当分母）
-- ============================================================
CREATE TABLE IF NOT EXISTS op_report (
    report_id           INTEGER PRIMARY KEY AUTOINCREMENT,
    stat_period         TEXT NOT NULL UNIQUE,
    target_user_count   INTEGER,
    covered_user_count  INTEGER NOT NULL,
    coverage_rate       REAL,
    week_active_count   INTEGER,
    usage_freq          REAL,
    created_time        TEXT
);

-- ============================================================
-- 迁移脚本：去掉 department 部门维度表
-- ============================================================
--
-- 背景：部门原先是一张自关联的树表（`department`，一至六层），页面上的部门
--       展示成「网络产品线 > 无线产品部 > 无线研发中心 …」的多层路径，需要
--       在 Java 侧把树拼成路径再截断。实际业务里这个树只用来取**一个部门名称**，
--       却带来了三处成本：
--         1) 每次查询都要 `LEFT JOIN department`（明细查询 JOIN 两次）；
--         2) `InspectItemService` 要额外查一次全量部门、在内存里建 12 层路径；
--         3) 还得有个每天 02:00 的定时任务去刷新部门树。
--
-- 本次改为「部门就是一个名称字段」：
--   · `employee.dept_name`   —— 员工所在部门名称（看板「提交人部门」取它）
--   · `insp_item.dept_id`    —— 巡检项所属部门编码（原 `module_code` 改名而来，
--                               语义本来就是部门编码，不再重复建列）
--   · `insp_item.dept_name`  —— 巡检项所属部门名称（看板「所属部门」取它）
--
--   巡检项所属部门是**巡检项自己的属性**，来源是上报该巡检项的**上报人部门**：
--   以上报时最后一次上报人的部门为准（见 InspectIngestService#ingest）。
--
--   `employee.dept_id` 保留不动，只是不再需要一张表去翻译它。
--
-- 表数 5 → 4，索引 11 → 10（删 idx_department_parent / idx_department_level /
-- idx_item_module，增 idx_employee_dept_name / idx_item_dept）。
--
-- ⚠️ **必须先执行本脚本再启动应用**：`schema.sql` 用的是
--    `CREATE TABLE IF NOT EXISTS`，它只建表、不改表；老库带着 `department`
--    和 `module_code` 直接启动，新代码会因为找不到 `dept_name` 列而报错。
--
-- ⚠️ 执行前请先备份数据库文件（本脚本会重建两张表）。
--
-- ============================================================
-- SQLite（默认 profile）
--   sqlite3 inspect-stats-cloud/inspect_stats.db < docs/数据库迁移-去掉部门表.sql
-- ============================================================

PRAGMA foreign_keys = OFF;

BEGIN;

-- ------------------------------------------------------------
-- 1) employee：重建表以加入 dept_name（并让列顺序与新 schema.sql 一致）
--    部门名称从 department 回填；dept_id 在部门表里找不到时留 NULL，
--    页面显示为 '-'，不会报错。
-- ------------------------------------------------------------
CREATE TABLE employee_new (
    emp_no       TEXT NOT NULL,
    emp_name     TEXT NOT NULL,
    dept_id      TEXT,
    dept_name    TEXT,
    email        TEXT,
    status       TEXT,
    created_time TEXT,
    CONSTRAINT pk_employee PRIMARY KEY (emp_no)
);

INSERT INTO employee_new (emp_no, emp_name, dept_id, dept_name, email, status, created_time)
SELECT e.emp_no,
       e.emp_name,
       e.dept_id,
       d.dept_name,
       e.email,
       e.status,
       e.created_time
FROM employee e
LEFT JOIN department d ON d.dept_id = e.dept_id;

DROP TABLE employee;
ALTER TABLE employee_new RENAME TO employee;

CREATE INDEX IF NOT EXISTS idx_employee_dept      ON employee (dept_id);
CREATE INDEX IF NOT EXISTS idx_employee_dept_name ON employee (dept_name);

-- ------------------------------------------------------------
-- 2) insp_item：module_code 改名 dept_id，并新增 dept_name
--    部门名称从 department 回填；原 module_code 为空或对不上部门的留 NULL
--    （页面显示为「未分类」）。
-- ------------------------------------------------------------
CREATE TABLE insp_item_new (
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

INSERT INTO insp_item_new (item_id, dept_id, dept_name, item_name_cn, item_name_en, check_category,
                           item_category, version_range, version_code, product_model, product_type,
                           omrp_link, is_push, onnet_cost_seconds, code_lines, is_active, status,
                           created_time, updated_time)
SELECT i.item_id,
       i.module_code,
       d.dept_name,
       i.item_name_cn,
       i.item_name_en,
       i.check_category,
       i.item_category,
       i.version_range,
       i.version_code,
       i.product_model,
       i.product_type,
       i.omrp_link,
       i.is_push,
       i.onnet_cost_seconds,
       i.code_lines,
       i.is_active,
       i.status,
       i.created_time,
       i.updated_time
FROM insp_item i
LEFT JOIN department d ON d.dept_id = i.module_code;

DROP TABLE insp_item;
ALTER TABLE insp_item_new RENAME TO insp_item;

CREATE INDEX IF NOT EXISTS idx_item_dept         ON insp_item (dept_id);
CREATE INDEX IF NOT EXISTS idx_item_category     ON insp_item (check_category);
CREATE INDEX IF NOT EXISTS idx_item_active       ON insp_item (is_active);
CREATE INDEX IF NOT EXISTS idx_item_product_type ON insp_item (product_type);
CREATE INDEX IF NOT EXISTS idx_item_version_code ON insp_item (version_code);

-- ------------------------------------------------------------
-- 3) 兜底回填：dept_id / dept_name 仍为空的巡检项，按「最后一次上报人的部门」补齐
--    这正是新规则的数据来源 —— 巡检项的所属部门 = 上报该巡检项的人所在部门。
--    既没有提交记录、上报人又不在 employee 表里的巡检项保持为空（页面显示「未分类」）。
-- ------------------------------------------------------------
UPDATE insp_item
   SET dept_id = (SELECT e.dept_id
                    FROM insp_submit_record r
                    JOIN employee e ON e.emp_no = r.emp_no
                   WHERE r.item_id = insp_item.item_id
                     AND e.dept_id IS NOT NULL
                   ORDER BY r.submit_time DESC
                   LIMIT 1),
       dept_name = (SELECT e.dept_name
                      FROM insp_submit_record r
                      JOIN employee e ON e.emp_no = r.emp_no
                     WHERE r.item_id = insp_item.item_id
                       AND e.dept_id IS NOT NULL
                     ORDER BY r.submit_time DESC
                     LIMIT 1)
 WHERE dept_id IS NULL
   AND EXISTS (SELECT 1
                 FROM insp_submit_record r
                 JOIN employee e ON e.emp_no = r.emp_no
                WHERE r.item_id = insp_item.item_id
                  AND e.dept_id IS NOT NULL);

-- ------------------------------------------------------------
-- 4) 删除部门维度表
-- ------------------------------------------------------------
DROP INDEX IF EXISTS idx_department_parent;
DROP INDEX IF EXISTS idx_department_level;
DROP TABLE IF EXISTS department;

COMMIT;

-- 回收空间（SQLite 删表/重建后文件不会自动缩小）
VACUUM;

-- ============================================================
-- 校验（执行后应全部符合预期）
-- ============================================================
--
-- ① 只剩 4 张表：employee / insp_item / insp_submit_record / op_report
--      SELECT name FROM sqlite_master
--       WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name;
--
-- ② 共 10 个索引（不含 sqlite_autoindex）
--      SELECT name FROM sqlite_master
--       WHERE type='index' AND name NOT LIKE 'sqlite_%' ORDER BY name;
--
-- ③ 员工部门已回填（dept_name 应为空的行 = 部门表里找不到 dept_id 的）
--      SELECT emp_no, dept_id, dept_name FROM employee ORDER BY emp_no;
--      SELECT COUNT(*) FROM employee WHERE dept_id IS NOT NULL AND dept_name IS NULL;
--
-- ④ 巡检项所属部门已回填
--      SELECT item_id, dept_id, dept_name FROM insp_item ORDER BY item_id;
--      SELECT COUNT(*) FROM insp_item WHERE dept_id IS NOT NULL AND dept_name IS NULL;
--
-- ⑤ 行数应与迁移前一致（重建表不会丢行）
--      SELECT (SELECT COUNT(*) FROM employee)       AS emp,
--             (SELECT COUNT(*) FROM insp_item)      AS item,
--             (SELECT COUNT(*) FROM insp_submit_record) AS submit,
--             (SELECT COUNT(*) FROM op_report)      AS report;
--
-- ============================================================
-- PostgreSQL（profile: postgres）
--   psql -U postgres -d inspect_stats -f docs/数据库迁移-去掉部门表.sql
--   注意：PostgreSQL 不支持上面 SQLite 段的语法，请改用下面这组语句。
--   先在 PG 上执行这一段，再执行上面「校验」里的 ③④⑤（①的写法换成 pg_tables）。
-- ============================================================

-- BEGIN;
--
-- -- 1) employee 增加部门名称，并从部门表回填
-- ALTER TABLE employee ADD COLUMN IF NOT EXISTS dept_name VARCHAR(128);
-- UPDATE employee e
--    SET dept_name = d.dept_name
--   FROM department d
--  WHERE d.dept_id = e.dept_id
--    AND e.dept_name IS NULL;
-- CREATE INDEX IF NOT EXISTS idx_employee_dept_name ON employee (dept_name);
--
-- -- 2) insp_item：module_code 改名 dept_id，新增 dept_name 并回填
-- ALTER TABLE insp_item RENAME COLUMN module_code TO dept_id;
-- ALTER TABLE insp_item ADD COLUMN IF NOT EXISTS dept_name VARCHAR(128);
-- UPDATE insp_item i
--    SET dept_name = d.dept_name
--   FROM department d
--  WHERE d.dept_id = i.dept_id
--    AND i.dept_name IS NULL;
-- DROP INDEX IF EXISTS idx_item_module;
-- CREATE INDEX IF NOT EXISTS idx_item_dept ON insp_item (dept_id);
--
-- -- 3) 兜底回填：所属部门为空时，取「最后一次上报人的部门」
-- UPDATE insp_item i
--    SET dept_id = s.dept_id, dept_name = s.dept_name
--   FROM (SELECT DISTINCT ON (r.item_id) r.item_id, e.dept_id, e.dept_name
--           FROM insp_submit_record r
--           JOIN employee e ON e.emp_no = r.emp_no
--          WHERE e.dept_id IS NOT NULL
--          ORDER BY r.item_id, r.submit_time DESC) s
--  WHERE s.item_id = i.item_id
--    AND i.dept_id IS NULL;
--
-- -- 4) 删除部门维度表
-- DROP INDEX IF EXISTS idx_department_parent;
-- DROP INDEX IF EXISTS idx_department_level;
-- DROP TABLE IF EXISTS department CASCADE;
--
-- COMMIT;
--
-- -- 校验：SELECT tablename FROM pg_tables WHERE schemaname='public' ORDER BY tablename;

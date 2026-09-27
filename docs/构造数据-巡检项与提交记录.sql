-- ============================================================
-- 数据构造脚本：巡检项主表 + 巡检提交记录
-- ============================================================
--
-- 手工执行的灌数脚本（不会被应用自动执行）。用于在清空后的库里
-- 造出一份可看的运营数据：巡检项目录 + 近 180 天的提交流水。
--
-- ⚠️ 前提：`department` 与 `employee` 为空时，模块名/部门/姓名都渲染不出来，
--    因此本脚本**附带**了这两张维度表的配套数据（见第 3 节）。
--    正常情况下它们由 `EmployeeInfoService`（预留）刷新；不需要时删掉第 3 节即可。
--
-- 幂等性：
--   - `insp_item` 用 ON CONFLICT DO UPDATE，重复执行只刷新不重复
--   - `insp_submit_record` 执行前先删掉本脚本上次造的数据（remark 以 `seed-` 开头），
--     **不会碰真实上报数据**（真实数据的 remark 是 X-Request-ID）
--   - `department` / `employee` 同样用 ON CONFLICT DO UPDATE
--
-- 数据库：SQLite（默认 profile）。PostgreSQL 的差异见文末说明。
-- 执行：
--   sqlite3 inspect-stats-cloud/inspect_stats.db < docs/构造数据-巡检项与提交记录.sql
-- ============================================================


-- ============================================================
-- 1. 巡检项主表（20 条）
-- ------------------------------------------------------------
-- module_code 存的是 department 表的**叶子节点 dept_id**（模块 = 部门叶子节点）；
-- 与第 3 节的部门数据一一对应。
-- ============================================================
INSERT INTO insp_item (
    item_id, module_code, item_name_cn, item_name_en, check_category, item_category,
    version_range, version_code, product_model, product_type, omrp_link, is_push,
    onnet_cost_seconds, code_lines, is_active, status, created_time, updated_time
) VALUES
('INS-WL-0012',  'D5-WL',    '小区覆盖质量核查',     'Cell Coverage Check',        '网络质量', '覆盖类', 'V200R002-V220R001', 'V200R002', 'NR800/NR2600',  '分布式',   'https://omrp.example.com/insp/INS-WL-0012',  1, 2.6, 2840, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-CN-0033',  'D4-CN',    '信令链路状态核查',     'Signaling Link Check',       '可靠性',   '链路类', 'V210R001+',         'V210R001', 'CloudCore',     '分布式',   'https://omrp.example.com/insp/INS-CN-0033',  1, 3.1, 3620, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-TR-0018',  'D5-OPS',   '光功率劣化检测',       'Optical Power Degrade',      '性能',     '光路类', 'V200R001+',         'V200R001', 'OTN/PTN',       '闪存',     'https://omrp.example.com/insp/INS-TR-0018',  1, 1.9, 1980, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-DC-0007',  'D4-CLOUD', '虚拟机资源利用率核查', 'VM Utilization Check',       '资源',     '容量类', 'V220R001+',         'V220R001', 'FusionCloud',   '超融合',   'https://omrp.example.com/insp/INS-DC-0007',  0, 4.2, 4210, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-TM-0021',  'D4-TERM',  '终端协议栈一致性',     'Terminal Stack Conformance', '一致性',   '协议类', 'V200R002-V210R002', 'V200R002', '5G CPE',        '分布式',   'https://omrp.example.com/insp/INS-TM-0021',  0, 1.4, 1450, 0, 'deprecated', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-SEC-0009', 'D4-SEC',   '高危漏洞暴露核查',     'Vuln Exposure Check',        '安全',     '漏洞类', 'V210R001+',         'V210R001', 'All',           '数据保护', 'https://omrp.example.com/insp/INS-SEC-0009', 1, 2.2, 2360, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-WL-0027',  'D5-WL',    '干扰源定位分析',       'Interference Localization',  '性能',     '干扰类', 'V210R001+',         'V210R001', 'NR800',         '分布式',   'https://omrp.example.com/insp/INS-WL-0027',  1, 2.9, 3120, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-CN-0045',  'D4-CN',    '用户面时延基线核查',   'UserPlane Latency Baseline', '性能',     '时延类', 'V210R002+',         'V210R002', 'CloudCore',     '超融合',   'https://omrp.example.com/insp/INS-CN-0045',  1, 3.4, 2680, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-DC-0015',  'D4-CLOUD', '存储存活扇区巡检',     'Storage Bad Sector Inspect', '可靠性',   '硬件类', 'V220R001+',         'V220R001', 'OceanStor',     '闪存',     'https://omrp.example.com/insp/INS-DC-0015',  0, 1.8, 1740, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-TR-0034',  'D5-OPS',   '时钟同步偏差检测',     'Clock Sync Deviation',       '可靠性',   '同步类', 'V200R001+',         'V200R001', 'PTN',           '数据保护', 'https://omrp.example.com/insp/INS-TR-0034',  1, 2.5, 2210, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-WL-0031',  'D5-WL',    '邻区关系一致性核查',   'Neighbor Relation Check',    '网络质量', '邻区类', 'V200R002+',         'V200R002', 'NR800',         '闪存',     'https://omrp.example.com/insp/INS-WL-0031',  1, 2.1, 1980, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-CN-0052',  'D4-CN',    '网元心跳连通性检测',   'NE Heartbeat Check',         '可靠性',   '连通类', 'V210R001+',         'V210R001', 'CloudCore',     '分布式',   'https://omrp.example.com/insp/INS-CN-0052',  0, 1.6, 1320, 0, 'deprecated', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-DC-0022',  'D4-CLOUD', '分布式存储副本一致性', 'Replica Consistency',        '可靠性',   '副本类', 'V220R001+',         'V220R001', 'FusionStorage', '分布式',   'https://omrp.example.com/insp/INS-DC-0022',  0, 3.8, 3860, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-SEC-0017', 'D4-SEC',   '弱口令基线核查',       'Weak Password Baseline',     '安全',     '基线类', 'V210R001+',         'V210R001', 'All',           '数据保护', 'https://omrp.example.com/insp/INS-SEC-0017', 1, 1.2,  980, 0, 'deprecated', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-TM-0028',  'D4-TERM',  '终端能耗基线核查',     'Terminal Power Baseline',    '性能',     '能耗类', 'V200R002+',         'V200R002', '5G CPE',        '超融合',   'https://omrp.example.com/insp/INS-TM-0028',  0, 1.3, 1120, 0, 'deprecated', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-CN-0039',  'D4-CN',    '信令风暴防护核查',     'Signaling Storm Guard',      '安全',     '防护类', 'V210R002+',         'V210R002', 'CloudCore',     '数据保护', 'https://omrp.example.com/insp/INS-CN-0039',  1, 2.8, 2540, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-WL-0040',  'D5-WL',    '上行底噪检测',         'Uplink Noise Floor Check',   '性能',     '底噪类', 'V210R001+',         'V210R001', 'NR2600',        '分布式',   'https://omrp.example.com/insp/INS-WL-0040',  1, 1.9, 1560, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-DC-0031',  'D4-CLOUD', '超融合节点健康巡检',   'HCI Node Health Check',      '可靠性',   '节点类', 'V220R001+',         'V220R001', 'FusionCube',    '超融合',   'https://omrp.example.com/insp/INS-DC-0031',  1, 3.2, 3040, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-SEC-0024', 'D4-SEC',   '数据备份完整性核查',   'Backup Integrity Check',     '数据保护', '备份类', 'V210R002+',         'V210R002', 'All',           '数据保护', 'https://omrp.example.com/insp/INS-SEC-0024', 0, 2.4, 1880, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('INS-TM-0033',  'D4-TERM',  '终端安全合规核查',     'Terminal Compliance Check',  '安全',     '合规类', 'V200R002+',         'V200R002', '5G CPE',        '数据保护', 'https://omrp.example.com/insp/INS-TM-0033',  1, 1.5, 1240, 1, 'active',     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON CONFLICT (item_id) DO UPDATE SET
    module_code        = excluded.module_code,
    item_name_cn       = excluded.item_name_cn,
    item_name_en       = excluded.item_name_en,
    check_category     = excluded.check_category,
    item_category      = excluded.item_category,
    version_range      = excluded.version_range,
    version_code       = excluded.version_code,
    product_model      = excluded.product_model,
    product_type       = excluded.product_type,
    omrp_link          = excluded.omrp_link,
    is_push            = excluded.is_push,
    onnet_cost_seconds = excluded.onnet_cost_seconds,
    code_lines         = excluded.code_lines,
    is_active          = excluded.is_active,
    status             = excluded.status,
    updated_time       = excluded.updated_time;


-- ============================================================
-- 2. 巡检提交记录
-- ------------------------------------------------------------
-- 先清掉本脚本上次造的数据（remark 以 seed- 开头），真实上报数据不受影响。
-- ============================================================
DELETE FROM insp_submit_record WHERE remark LIKE 'seed-%';

-- 2.1 首次提交（每个巡检项一条，记「新增」）
--     这是看板「季度巡检项统计」里柱状图的口径来源，因此**刻意把各巡检项的
--     创建时间错开**（230 天前 ~ 21 天前，每项差 11 天），让 Q1/Q2/Q3 都有新增，
--     而不是把 20 条全堆在同一个季度。
WITH RECURSIVE
emps(rn, emp_no) AS (
              SELECT 0, 'A10256'
    UNION ALL SELECT 1, 'A10412'
    UNION ALL SELECT 2, 'A10788'
    UNION ALL SELECT 3, 'A10933'
    UNION ALL SELECT 4, 'A11201'
    UNION ALL SELECT 5, 'A11475'
),
items AS (
    SELECT item_id, omrp_link, version_code,
           ROW_NUMBER() OVER (ORDER BY item_id) - 1 AS rn
    FROM insp_item
)
INSERT INTO insp_submit_record (item_id, emp_no, omrp_link, version_code, submit_type, submit_time, remark)
SELECT i.item_id,
       e.emp_no,
       i.omrp_link,
       i.version_code,
       '新增',
       datetime('now', '-' || (230 - i.rn * 11) || ' day', '+' || (9 + (i.rn % 8)) || ' hours'),
       'seed-new-' || i.item_id
FROM items i
JOIN emps e ON e.rn = i.rn % 6;

-- 2.2 常规提交历史（近 180 天，每天 6 条，在全部巡检项上轮转，记「更新」）
--     只生成**在该巡检项创建之后**的记录（否则会出现「先更新、后新增」的倒挂）。
--     因为每项的创建时间不同，越近的日期可选的巡检项越多，曲线自然呈上升趋势。
--     调密度改 s.n / 6 里的分母与 n < 1079 的上界（两者要保持 6 × 180 的关系）。
--     时间取 [181 天前, 2 天前]，**刻意不落在今天/未来** —— 否则按时间倒序的
--     「最新更新的巡检项」会显示尚未发生的数据。
WITH RECURSIVE
seq(n) AS (
    SELECT 0
    UNION ALL
    SELECT n + 1 FROM seq WHERE n < 1079
),
emps(rn, emp_no) AS (
              SELECT 0, 'A10256'
    UNION ALL SELECT 1, 'A10412'
    UNION ALL SELECT 2, 'A10788'
    UNION ALL SELECT 3, 'A10933'
    UNION ALL SELECT 4, 'A11201'
    UNION ALL SELECT 5, 'A11475'
),
items AS (
    SELECT item_id, omrp_link, version_code,
           ROW_NUMBER() OVER (ORDER BY item_id) - 1 AS rn
    FROM insp_item
)
INSERT INTO insp_submit_record (item_id, emp_no, omrp_link, version_code, submit_type, submit_time, remark)
SELECT i.item_id,
       e.emp_no,
       i.omrp_link,
       i.version_code,
       '更新',
       datetime('now', '-' || (181 - (s.n / 6)) || ' day', '+' || (8 + (s.n % 10)) || ' hours'),
       'seed-' || i.item_id || '-' || s.n
FROM seq s
JOIN items i ON i.rn = s.n % (SELECT COUNT(*) FROM insp_item)
JOIN emps  e ON e.rn = i.rn % 6
WHERE (181 - (s.n / 6)) < (230 - i.rn * 11);


-- ============================================================
-- 3. 配套维度数据：部门 + 员工
-- ------------------------------------------------------------
-- 正常情况下这两张表由 EmployeeInfoService（预留，当前空实现）刷新。
-- 这里补一份静态数据，好让「模块名 / 部门 / 提交人姓名」能渲染出来。
-- 不需要就删掉本节。
-- ============================================================
INSERT INTO department (dept_id, parent_id, dept_name, dept_level) VALUES
('D1-NET',   NULL,      '网络产品线',     1),
('D2-WL',    'D1-NET',  '无线产品部',     2),
('D3-WL',    'D2-WL',   '无线研发中心',   3),
('D4-WL',    'D3-WL',   '无线接入二部',   4),
('D5-WL',    'D4-WL',   '覆盖优化组',     5),
('D2-CN',    'D1-NET',  '核心网产品部',   2),
('D3-CN',    'D2-CN',   '核心网研发中心', 3),
('D4-CN',    'D3-CN',   '信令组',         4),
('D2-OPS',   'D1-NET',  '网络运维部',     2),
('D3-OPS',   'D2-OPS',  '运维支持中心',   3),
('D4-OPS',   'D3-OPS',  '现场运维组',     4),
('D5-OPS',   'D4-OPS',  '华南片区',       5),
('D2-SEC',   'D1-NET',  '网络安全部',     2),
('D3-SEC',   'D2-SEC',  '安全研究中心',   3),
('D4-SEC',   'D3-SEC',  '漏洞挖掘组',     4),
('D1-CLOUD', NULL,      '云与计算产品线', 1),
('D2-CLOUD', 'D1-CLOUD','云平台部',       2),
('D3-CLOUD', 'D2-CLOUD','云数据库中心',   3),
('D4-CLOUD', 'D3-CLOUD','数据库组',       4),
('D1-TERM',  NULL,      '终端产品线',     1),
('D2-TERM',  'D1-TERM', '终端技术部',     2),
('D3-TERM',  'D2-TERM', '终端协议中心',   3),
('D4-TERM',  'D3-TERM', '协议栈组',       4)
ON CONFLICT (dept_id) DO UPDATE SET
    parent_id  = excluded.parent_id,
    dept_name  = excluded.dept_name,
    dept_level = excluded.dept_level;

INSERT INTO employee (emp_no, emp_name, dept_id, email, status, created_time) VALUES
('A10256', '张伟', 'D5-WL',    'zhangwei@example.com',   'active', CURRENT_TIMESTAMP),
('A10412', '李娜', 'D4-CN',    'lina@example.com',       'active', CURRENT_TIMESTAMP),
('A10788', '王强', 'D4-CLOUD', 'wangqiang@example.com',  'active', CURRENT_TIMESTAMP),
('A10933', '赵敏', 'D5-OPS',   'zhaomin@example.com',    'active', CURRENT_TIMESTAMP),
('A11201', '陈晨', 'D4-TERM',  'chenchen@example.com',   'active', CURRENT_TIMESTAMP),
('A11475', '刘洋', 'D4-SEC',   'liuyang@example.com',    'active', CURRENT_TIMESTAMP)
ON CONFLICT (emp_no) DO UPDATE SET
    emp_name = excluded.emp_name,
    dept_id  = excluded.dept_id,
    email    = excluded.email,
    status   = excluded.status;


-- ============================================================
-- 4. 校验
-- ============================================================
--   SELECT 'insp_item',          COUNT(*) FROM insp_item
--   UNION ALL SELECT 'insp_submit_record', COUNT(*) FROM insp_submit_record
--   UNION ALL SELECT '  其中新增',          COUNT(*) FROM insp_submit_record WHERE submit_type = '新增'
--   UNION ALL SELECT 'department',         COUNT(*) FROM department
--   UNION ALL SELECT 'employee',           COUNT(*) FROM employee;
--
--   -- 提交时间范围
--   SELECT MIN(submit_time), MAX(submit_time) FROM insp_submit_record;
--
-- 只回滚本脚本造的数据：
--   DELETE FROM insp_submit_record WHERE remark LIKE 'seed-%';


-- ============================================================
-- PostgreSQL（profile: postgres）差异说明
-- ------------------------------------------------------------
-- 本脚本按 SQLite 编写，改用 PostgreSQL 需要替换日期表达式：
--
--   datetime('now', '-181 day', '+8 hours')
--     →  NOW() - make_interval(days => 181) + make_interval(hours => 8)
--
--   动态偏移（第 2 节）：
--   datetime('now', '-' || (181 - (s.n / 6)) || ' day', '+' || (8 + (s.n % 10)) || ' hours')
--     →  NOW() - make_interval(days  => (181 - (s.n / 6)))
--              + make_interval(hours => (8 + (s.n % 10)))
--
--   错开的创建时间（第 2.1 节）：
--   datetime('now', '-' || (230 - i.rn * 11) || ' day', '+' || (9 + (i.rn % 8)) || ' hours')
--     →  NOW() - make_interval(days  => (230 - i.rn * 11))
--              + make_interval(hours => (9 + (i.rn % 8)))
--
-- 其余语法（WITH RECURSIVE、ROW_NUMBER() OVER、ON CONFLICT ... DO UPDATE、
-- 整数除法 / 与取模 %）两种数据库通用。
-- ============================================================

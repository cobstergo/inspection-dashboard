-- ============================================================
-- 巡检项统计运营看板 - 演示数据 (PostgreSQL 12+)
-- 依据 docs/巡检统计运营看板demo.html 的数据契约生成。
--
-- 说明：每次应用启动都会重新灌入，且所有时间字段基于「当前时间」
--       反推，以保证「近7天 / 近14天 / 近30天 / 本季度」等时间
--       范围筛选始终有数据可展示。
--       如需关闭演示数据：删除 application-postgres.yml 中的
--       spring.sql.init.data-locations 配置即可。
-- ============================================================

DELETE FROM insp_submit_record;
DELETE FROM insp_item_version;
DELETE FROM op_report;
DELETE FROM insp_item;
DELETE FROM employee;
DELETE FROM department;
DELETE FROM insp_module;

-- ============================================================
-- 模块 / 产品领域维度
-- ============================================================
INSERT INTO insp_module (module_code, module_name, domain_code, domain_name) VALUES
('MOD-WL',  '无线网络',    'DOM-NET',   '网络产品线'),
('MOD-CN',  '核心网',      'DOM-NET',   '网络产品线'),
('MOD-TR',  '传输接入',    'DOM-NET',   '网络产品线'),
('MOD-SEC', '网络安全',    'DOM-NET',   '网络产品线'),
('MOD-DC',  '云/数据中心', 'DOM-CLOUD', '云与计算产品线'),
('MOD-TM',  '终端',        'DOM-TERM',  '终端产品线');

-- ============================================================
-- 部门维度表（树形，一至六层）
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
('D4-TERM',  'D3-TERM', '协议栈组',       4);

-- ============================================================
-- 员工表（提交人员信息）
-- ============================================================
INSERT INTO employee (emp_no, emp_name, dept_id, email, status, created_time) VALUES
('A10256', '张伟', 'D5-WL',    'zhangwei@example.com',  'active', NOW() - make_interval(days => 520)),
('A10412', '李娜', 'D4-CN',    'lina@example.com',      'active', NOW() - make_interval(days => 480)),
('A10788', '王强', 'D4-CLOUD', 'wangqiang@example.com', 'active', NOW() - make_interval(days => 450)),
('A10933', '赵敏', 'D5-OPS',   'zhaomin@example.com',   'active', NOW() - make_interval(days => 410)),
('A11201', '陈晨', 'D4-TERM',  'chenchen@example.com',  'active', NOW() - make_interval(days => 360)),
('A11475', '刘洋', 'D4-SEC',   'liuyang@example.com',   'active', NOW() - make_interval(days => 300));

-- ============================================================
-- 巡检项主表（巡检项基本信息）
-- ============================================================
INSERT INTO insp_item (item_id, module_code, item_name_cn, item_name_en, check_category, item_category,
                       version_range, product_model, product_type, omrp_link, is_push,
                       onnet_cost_seconds, code_lines, is_active, status, created_time, updated_time) VALUES
('INS-WL-0012',  'MOD-WL',  '小区覆盖质量核查',       'Cell Coverage Check',          '网络质量', '覆盖类', 'V200R002-V220R001', 'NR800/NR2600', '分布式',   'https://omrp.example.com/insp/INS-WL-0012',  1, 2.6, 2840, 1, 'active',     NOW() - make_interval(days => 700), NOW() - make_interval(days => 3)),
('INS-CN-0033',  'MOD-CN',  '信令链路状态核查',       'Signaling Link Check',         '可靠性',   '链路类', 'V210R001+',         'CloudCore',    '分布式',   'https://omrp.example.com/insp/INS-CN-0033',  1, 3.1, 3620, 1, 'active',     NOW() - make_interval(days => 690), NOW() - make_interval(days => 8)),
('INS-TR-0018',  'MOD-TR',  '光功率劣化检测',         'Optical Power Degrade',        '性能',     '光路类', 'V200R001+',         'OTN/PTN',      '闪存',     'https://omrp.example.com/insp/INS-TR-0018',  1, 1.9, 1980, 1, 'active',     NOW() - make_interval(days => 660), NOW() - make_interval(days => 13)),
('INS-DC-0007',  'MOD-DC',  '虚拟机资源利用率核查',   'VM Utilization Check',         '资源',     '容量类', 'V220R001+',         'FusionCloud',  '超融合',   'https://omrp.example.com/insp/INS-DC-0007',  0, 4.2, 4210, 1, 'active',     NOW() - make_interval(days => 640), NOW() - make_interval(days => 18)),
('INS-TM-0021',  'MOD-TM',  '终端协议栈一致性',       'Terminal Stack Conformance',   '一致性',   '协议类', 'V200R002-V210R002', '5G CPE',       '分布式',   'https://omrp.example.com/insp/INS-TM-0021',  0, 1.4, 1450, 0, 'deprecated', NOW() - make_interval(days => 620), NOW() - make_interval(days => 23)),
('INS-SEC-0009', 'MOD-SEC', '高危漏洞暴露核查',       'Vuln Exposure Check',          '安全',     '漏洞类', 'V210R001+',         'All',          '数据保护', 'https://omrp.example.com/insp/INS-SEC-0009', 1, 2.2, 2360, 1, 'active',     NOW() - make_interval(days => 600), NOW() - make_interval(days => 28)),
('INS-WL-0027',  'MOD-WL',  '干扰源定位分析',         'Interference Localization',    '性能',     '干扰类', 'V210R001+',         'NR800',        '分布式',   'https://omrp.example.com/insp/INS-WL-0027',  1, 2.9, 3120, 1, 'active',     NOW() - make_interval(days => 580), NOW() - make_interval(days => 33)),
('INS-CN-0045',  'MOD-CN',  '用户面时延基线核查',     'UserPlane Latency Baseline',   '性能',     '时延类', 'V210R002+',         'CloudCore',    '超融合',   'https://omrp.example.com/insp/INS-CN-0045',  1, 3.4, 2680, 1, 'active',     NOW() - make_interval(days => 560), NOW() - make_interval(days => 38)),
('INS-DC-0015',  'MOD-DC',  '存储存活扇区巡检',       'Storage Bad Sector Inspect',   '可靠性',   '硬件类', 'V220R001+',         'OceanStor',    '闪存',     'https://omrp.example.com/insp/INS-DC-0015',  0, 1.8, 1740, 1, 'active',     NOW() - make_interval(days => 540), NOW() - make_interval(days => 43)),
('INS-TR-0034',  'MOD-TR',  '时钟同步偏差检测',       'Clock Sync Deviation',         '可靠性',   '同步类', 'V200R001+',         'PTN',          '数据保护', 'https://omrp.example.com/insp/INS-TR-0034',  1, 2.5, 2210, 1, 'active',     NOW() - make_interval(days => 520), NOW() - make_interval(days => 48)),
('INS-WL-0031',  'MOD-WL',  '邻区关系一致性核查',     'Neighbor Relation Check',      '网络质量', '邻区类', 'V200R002+',         'NR800',        '闪存',     'https://omrp.example.com/insp/INS-WL-0031',  1, 2.1, 1980, 1, 'active',     NOW() - make_interval(days => 500), NOW() - make_interval(days => 53)),
('INS-CN-0052',  'MOD-CN',  '网元心跳连通性检测',     'NE Heartbeat Check',           '可靠性',   '连通类', 'V210R001+',         'CloudCore',    '分布式',   'https://omrp.example.com/insp/INS-CN-0052',  0, 1.6, 1320, 0, 'deprecated', NOW() - make_interval(days => 480), NOW() - make_interval(days => 58)),
('INS-DC-0022',  'MOD-DC',  '分布式存储副本一致性',   'Replica Consistency',          '可靠性',   '副本类', 'V220R001+',         'FusionStorage','分布式',   'https://omrp.example.com/insp/INS-DC-0022',  0, 3.8, 3860, 1, 'active',     NOW() - make_interval(days => 460), NOW() - make_interval(days => 63)),
('INS-SEC-0017', 'MOD-SEC', '弱口令基线核查',         'Weak Password Baseline',       '安全',     '基线类', 'V210R001+',         'All',          '数据保护', 'https://omrp.example.com/insp/INS-SEC-0017', 1, 1.2,  980, 0, 'deprecated', NOW() - make_interval(days => 440), NOW() - make_interval(days => 68)),
('INS-TM-0028',  'MOD-TM',  '终端能耗基线核查',       'Terminal Power Baseline',      '性能',     '能耗类', 'V200R002+',         '5G CPE',       '超融合',   'https://omrp.example.com/insp/INS-TM-0028',  0, 1.3, 1120, 0, 'deprecated', NOW() - make_interval(days => 420), NOW() - make_interval(days => 73)),
('INS-CN-0039',  'MOD-CN',  '信令风暴防护核查',       'Signaling Storm Guard',        '安全',     '防护类', 'V210R002+',         'CloudCore',    '数据保护', 'https://omrp.example.com/insp/INS-CN-0039',  1, 2.8, 2540, 1, 'active',     NOW() - make_interval(days => 400), NOW() - make_interval(days => 78)),
('INS-WL-0040',  'MOD-WL',  '上行底噪检测',           'Uplink Noise Floor Check',     '性能',     '底噪类', 'V210R001+',         'NR2600',       '分布式',   'https://omrp.example.com/insp/INS-WL-0040',  1, 1.9, 1560, 1, 'active',     NOW() - make_interval(days => 380), NOW() - make_interval(days => 83)),
('INS-DC-0031',  'MOD-DC',  '超融合节点健康巡检',     'HCI Node Health Check',        '可靠性',   '节点类', 'V220R001+',         'FusionCube',   '超融合',   'https://omrp.example.com/insp/INS-DC-0031',  1, 3.2, 3040, 1, 'active',     NOW() - make_interval(days => 360), NOW() - make_interval(days => 88)),
('INS-SEC-0024', 'MOD-SEC', '数据备份完整性核查',     'Backup Integrity Check',       '数据保护', '备份类', 'V210R002+',         'All',          '数据保护', 'https://omrp.example.com/insp/INS-SEC-0024', 0, 2.4, 1880, 1, 'active',     NOW() - make_interval(days => 340), NOW() - make_interval(days => 93)),
('INS-TM-0033',  'MOD-TM',  '终端安全合规核查',       'Terminal Compliance Check',    '安全',     '合规类', 'V200R002+',         '5G CPE',       '数据保护', 'https://omrp.example.com/insp/INS-TM-0033',  1, 1.5, 1240, 1, 'active',     NOW() - make_interval(days => 320), NOW() - make_interval(days => 98));

-- ============================================================
-- 巡检项版本表（每个巡检项取 version_range 的主版本）
-- ============================================================
INSERT INTO insp_item_version (item_id, version_code, code_lines, onnet_cost_seconds, effective_time, created_time)
SELECT i.item_id,
       CASE
         WHEN i.version_range LIKE '%-%' THEN SUBSTR(i.version_range, 1, STRPOS(i.version_range, '-') - 1)
         WHEN i.version_range LIKE '%+'   THEN SUBSTR(i.version_range, 1, LENGTH(i.version_range) - 1)
         ELSE i.version_range
       END,
       i.code_lines,
       i.onnet_cost_seconds,
       NOW() - make_interval(days => 200),
       NOW() - make_interval(days => 200)
FROM insp_item i;

-- ============================================================
-- 提交记录表（近 730 天，每天约 4 条，按 20 个巡检项轮转）
-- 每个巡检项的提交人恒为其负责人，因此「最新提交人」即该负责人。
-- 时间一律取「至少 1 天前」，避免生成出晚于当前时刻的未来数据。
-- ============================================================
WITH RECURSIVE seq(n) AS (
    SELECT 0
    UNION ALL
    SELECT n + 1 FROM seq WHERE n < 4379
),
item_map(rn, item_id, emp_no) AS (
              SELECT 0,  'INS-WL-0012',  'A10256'
    UNION ALL SELECT 1,  'INS-CN-0033',  'A10412'
    UNION ALL SELECT 2,  'INS-TR-0018',  'A10933'
    UNION ALL SELECT 3,  'INS-DC-0007',  'A10788'
    UNION ALL SELECT 4,  'INS-TM-0021',  'A11201'
    UNION ALL SELECT 5,  'INS-SEC-0009', 'A11475'
    UNION ALL SELECT 6,  'INS-WL-0027',  'A10256'
    UNION ALL SELECT 7,  'INS-CN-0045',  'A10412'
    UNION ALL SELECT 8,  'INS-DC-0015',  'A10788'
    UNION ALL SELECT 9,  'INS-TR-0034',  'A10933'
    UNION ALL SELECT 10, 'INS-WL-0031',  'A10256'
    UNION ALL SELECT 11, 'INS-CN-0052',  'A10412'
    UNION ALL SELECT 12, 'INS-DC-0022',  'A10788'
    UNION ALL SELECT 13, 'INS-SEC-0017', 'A11475'
    UNION ALL SELECT 14, 'INS-TM-0028',  'A11201'
    UNION ALL SELECT 15, 'INS-CN-0039',  'A10412'
    UNION ALL SELECT 16, 'INS-WL-0040',  'A10256'
    UNION ALL SELECT 17, 'INS-DC-0031',  'A10788'
    UNION ALL SELECT 18, 'INS-SEC-0024', 'A11475'
    UNION ALL SELECT 19, 'INS-TM-0033',  'A11201'
)
INSERT INTO insp_submit_record (item_id, emp_no, version_code, submit_type, submit_time, remark)
SELECT m.item_id,
       m.emp_no,
       'V200R001',
       CASE WHEN (seq.n + m.rn) % 3 = 0 THEN '新增' ELSE '更新' END,
       NOW() - make_interval(days => (seq.n / 6 + 1))
             + make_interval(hours => (8 + ((seq.n * 7 + m.rn * 3) % 12))),
       'DEMO'
FROM seq
JOIN item_map m ON m.rn = seq.n % 20
WHERE ((seq.n * 37 + (seq.n / 6) * 13) % 100) < 72;

-- ============================================================
-- 运营对比分析报告（本期 = 当前季度，上期 = 上一季度）
-- ============================================================
INSERT INTO op_report (stat_period, target_user_count, covered_user_count, coverage_rate,
                       week_active_count, usage_freq, cumulative_feedback, closure_rate, created_time) VALUES
(to_char(NOW(), 'YYYY') || '-Q' || to_char(NOW(), 'Q'),
 2400, 1968, 82.0, 1412, 6.5, 35204, 91.3, NOW()),

(to_char(NOW() - INTERVAL '3 months', 'YYYY') || '-Q' || to_char(NOW() - INTERVAL '3 months', 'Q'),
 2300, 1854, 80.6, 1348, 6.1, 29872, 89.2, NOW() - INTERVAL '3 months');

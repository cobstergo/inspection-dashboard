-- ============================================================
-- 内置巡检项主数据（巡检项基本信息）
-- ============================================================
--
-- 这是随应用一起发布的**巡检项目录**，由 InspectItemMasterService 在启动时
-- 与每日定时任务中重复执行（UPSERT，幂等）。上报接口**不再**创建巡检项 ——
-- 巡检项的模块、产品类型、版本号等基本信息都来自本文件。
--
-- 说明：
--   1. module_code 存的是 **department 表的叶子节点 dept_id**（模块 = 部门叶子节点）
--   2. version_range 是「支持的版本范围」，version_code 是「当前精确版本」
--   3. 使用 CURRENT_TIMESTAMP 与 ON CONFLICT ... DO UPDATE，两种数据库通用
--   4. 幂等：重复执行只会把已有巡检项刷新为本文档的值，不会产生重复行
--
-- 新增巡检项时：在下面追加一行，重启（或等每日任务）即可生效。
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

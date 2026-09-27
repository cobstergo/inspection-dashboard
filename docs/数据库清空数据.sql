-- ============================================================
-- 清空巡检统计数据库的全部业务数据
-- ============================================================
--
-- 只删数据，**保留表结构与索引**（7 张表 / 13 个索引）。
--
-- ⚠️ 注意：application.yml 里的 `spring.sql.init.data-locations` 若处于启用状态，
--    应用每次启动都会重新灌入演示数据，清空只对本次生效。该行目前已注释掉。
--
-- 执行前建议备份：copy inspect_stats.db inspect_stats.db.bak
--
-- ============================================================
-- SQLite（默认 profile）
--   sqlite3 inspect-stats-cloud/inspect_stats.db < docs/数据库清空数据.sql
-- ============================================================

DELETE FROM insp_module;
DELETE FROM department;
DELETE FROM employee;
DELETE FROM insp_item;
DELETE FROM insp_item_version;
DELETE FROM insp_submit_record;
DELETE FROM op_report;

-- 重置自增计数器，使新数据的主键从 1 重新开始。
-- 对应的自增列：insp_item_version.id、insp_submit_record.submit_id、op_report.report_id
DELETE FROM sqlite_sequence;

-- 回收空间（SQLite 删数据后文件不会自动缩小）
VACUUM;

-- 校验（7 张表应全部为 0）：
--   SELECT 'insp_module', COUNT(*) FROM insp_module
--   UNION ALL SELECT 'department', COUNT(*) FROM department
--   UNION ALL SELECT 'employee', COUNT(*) FROM employee
--   UNION ALL SELECT 'insp_item', COUNT(*) FROM insp_item
--   UNION ALL SELECT 'insp_item_version', COUNT(*) FROM insp_item_version
--   UNION ALL SELECT 'insp_submit_record', COUNT(*) FROM insp_submit_record
--   UNION ALL SELECT 'op_report', COUNT(*) FROM op_report;

-- ============================================================
-- PostgreSQL（profile: postgres）— 同样只清数据，保留表结构
-- ============================================================

-- TRUNCATE TABLE insp_module, department, employee, insp_item,
--                insp_item_version, insp_submit_record, op_report
--   RESTART IDENTITY;

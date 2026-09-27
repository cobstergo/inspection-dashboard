-- ============================================================
-- 迁移脚本：删除 V1「巡检生成记录」模型的遗留表
-- ============================================================
--
-- 背景：schema.sql / schema-postgres.sql 里已经不再创建这些表，但
--       `CREATE TABLE IF NOT EXISTS` **只会建表、不会删表**，所以已经存在的
--       数据库不会自动跟随变更 —— 必须手工执行本脚本。
--
-- 涉及的表（共 5 张）：
--   inspect_generation_records  V1 上报流水表，其 Controller/Service/Mapper/Entity
--                               已随本次改动整体删除，代码中零引用
--   users                       鉴权表，AuthController 从未实现
--   clients                     地端客户端注册/令牌表，ClientMapper 已删除
--   inspect_types               巡检类型字典表，InspectTypeMapper 已删除
--   stats_daily                 日统计聚合表，属早先移除的缓存方案
--
-- 执行前请先备份数据库文件。
--
-- ============================================================
-- SQLite（默认 profile）
--   sqlite3 inspect_stats.db < docs/数据库迁移-删除V1遗留表.sql
-- ============================================================

DROP TABLE IF EXISTS inspect_generation_records;
DROP TABLE IF EXISTS users;
DROP TABLE IF EXISTS clients;
DROP TABLE IF EXISTS inspect_types;
DROP TABLE IF EXISTS stats_daily;

-- 回收空间：SQLite 删表后文件不会自动缩小，VACUUM 可回收（实测约 6.4 MB → 数百 KB）
VACUUM;

-- 迁移后应只剩 7 张表：
--   insp_module, department, employee, insp_item,
--   insp_item_version, insp_submit_record, op_report
-- （注：`insp_item_version` 后续已并入 `insp_item.version_code`，
--   见 docs/数据库迁移-合并版本表.sql；本脚本执行后若已跑过合并脚本，则只剩 6 张表）
--
-- 校验：
--   SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name;

-- ============================================================
-- PostgreSQL（profile: postgres）
--   psql -U postgres -d inspect_stats -f docs/数据库迁移-删除V1遗留表.sql
--   注意：PostgreSQL 不支持上面 SQLite 段的语法直接连跑，请改用下面这组语句
-- ============================================================

-- DROP TABLE IF EXISTS inspect_generation_records CASCADE;
-- DROP TABLE IF EXISTS users CASCADE;
-- DROP TABLE IF EXISTS clients CASCADE;
-- DROP TABLE IF EXISTS inspect_types CASCADE;
-- DROP TABLE IF EXISTS stats_daily CASCADE;

-- 校验：
--   SELECT tablename FROM pg_tables WHERE schemaname='public' ORDER BY tablename;

-- ============================================================
-- 迁移脚本：把 insp_item_version 合并进 insp_item
-- ============================================================
--
-- 背景：`insp_item_version` 与 `insp_item` 实际是 **1:1**（每个巡检项恰好一行），
--       且它的 4 个列（code_lines / onnet_cost_seconds / effective_time /
--       created_time）**只写不读** —— code_lines 与 insp_item.code_lines 逐行相同，
--       onnet_cost_seconds 恒为 NULL，effective_time 与 created_time 是同一个值。
--       唯一读取方（版本分布图）只用 version_code 分组。
--
--       因此改为：在 `insp_item` 上新增 `version_code` 列（最近一次上报的模板版本），
--       删除独立的版本表。表数 7 → 6，索引 13 → 12。
--
-- ⚠️ **必须先执行本脚本，再启动应用。**
--    schema.sql 用的是 `CREATE TABLE IF NOT EXISTS`，它只会建表、**不会给已存在的表加列**，
--    所以老库不迁移就会出现 `no such column: version_code`。
--
-- 执行前请先备份数据库文件。
--
-- ============================================================
-- SQLite（默认 profile）
--   sqlite3 inspect-stats-cloud/inspect_stats.db < docs/数据库迁移-合并版本表.sql
-- ============================================================

-- 1) 主表增加 version_code 列
--    注意：若该列已存在（例如已用新 schema 重建过库），此行会报 duplicate column，
--    此时跳过本行、直接从第 2 步往下执行即可。
ALTER TABLE insp_item ADD COLUMN version_code TEXT;

-- 2) 把版本表里的版本号回填进主表；同一巡检项有多条版本记录时取最新那条（id 最大）
UPDATE insp_item
SET version_code = (
      SELECT v.version_code
      FROM insp_item_version v
      WHERE v.item_id = insp_item.item_id
      ORDER BY v.id DESC
      LIMIT 1
    )
WHERE EXISTS (
      SELECT 1 FROM insp_item_version v2 WHERE v2.item_id = insp_item.item_id
    );

-- 3) 建立与原 idx_version_code 等价的索引，保证版本分组查询性能不变
CREATE INDEX IF NOT EXISTS idx_item_version_code ON insp_item (version_code);

-- 4) 删除版本表及其索引
DROP INDEX IF EXISTS idx_version_item;
DROP INDEX IF EXISTS idx_version_code;
DROP TABLE IF EXISTS insp_item_version;

-- 回收空间
VACUUM;

-- 校验：
--   表数应为 6：
--     SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name;
--   回填成功（应等于原版本表行数）：
--     SELECT COUNT(*) FROM insp_item WHERE version_code IS NOT NULL;

-- ============================================================
-- PostgreSQL（profile: postgres）
--   psql -U postgres -d inspect_stats -f docs/数据库迁移-合并版本表.sql
--   注意：PostgreSQL 不支持上面 SQLite 段的语法直接连跑，请改用下面这组语句
-- ============================================================

-- ALTER TABLE insp_item ADD COLUMN version_code VARCHAR(64);
--
-- UPDATE insp_item i
--    SET version_code = v.version_code
--   FROM (SELECT DISTINCT ON (item_id) item_id, version_code
--           FROM insp_item_version
--          ORDER BY item_id, id DESC) v
--  WHERE v.item_id = i.item_id;
--
-- CREATE INDEX IF NOT EXISTS idx_item_version_code ON insp_item (version_code);
-- DROP TABLE IF EXISTS insp_item_version CASCADE;

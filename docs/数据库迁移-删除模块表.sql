-- ============================================================
-- 迁移脚本：删除 insp_module 表，模块改由 department 叶子节点表示
-- ============================================================
--
-- 背景：`insp_module` 只提供一个 `module_code → module_name` 字典，而且它的 4 个列里
--       **只有 `module_name` 被读过**（2 处 LEFT JOIN）；`domain_code` / `domain_name`
--       **全项目零读取** —— `idx_insp_module_domain` 索引的正是一个没人读的列。
--       而「模块」就是部门维度表的**叶子节点**（`dept_level` 最深、无子部门的那层）。
--
--       因此删除该表，`insp_item.module_code` 直接存叶子部门的 `dept_id`。
--       表数 6 → 5，索引 12 → 11（删掉 idx_insp_module_domain）。
--
-- ⚠️ **数据迁移要点**：`insp_item.module_code` 原先存的是 `MOD-*` 之类的模块编码，
--    删表后需要把它们改写成对应的 `department.dept_id`。这一步**无法自动完成** ——
--    模块与部门的对应关系只有业务方知道。示例：
--
--      UPDATE insp_item SET module_code = 'D5-WL'    WHERE module_code = 'MOD-WL';
--      UPDATE insp_item SET module_code = 'D4-CN'    WHERE module_code = 'MOD-CN';
--      UPDATE insp_item SET module_code = 'D5-OPS'   WHERE module_code = 'MOD-TR';
--      UPDATE insp_item SET module_code = 'D4-SEC'   WHERE module_code = 'MOD-SEC';
--      UPDATE insp_item SET module_code = 'D4-CLOUD' WHERE module_code = 'MOD-DC';
--      UPDATE insp_item SET module_code = 'D4-TERM'  WHERE module_code = 'MOD-TM';
--
--    若原库的 `module_code` 本来就是部门 id，则无需改写，直接执行下面的删表即可。
--    若一时无法确定对应关系，也可以保持 NULL —— 看板会把它们归入「未分类」，不会报错。
--
-- 执行前请先备份数据库文件。
--
-- ============================================================
-- SQLite（默认 profile）
--   sqlite3 inspect-stats-cloud/inspect_stats.db < docs/数据库迁移-删除模块表.sql
-- ============================================================

-- 1) 先按业务对应关系改写 insp_item.module_code（见上方示例）
--    未映射的直接留 NULL 即可，查询用 LEFT JOIN，不会丢行。

-- 2) 删除模块表及其索引
DROP INDEX IF EXISTS idx_insp_module_domain;
DROP TABLE IF EXISTS insp_module;

-- 回收空间
VACUUM;

-- 校验：
--   表数应为 5：
--     SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name;
--   未被归类的巡检项（会显示为「未分类」）：
--     SELECT COUNT(*) FROM insp_item WHERE module_code IS NULL;
--   模块分布（应能 JOIN 到部门名）：
--     SELECT d.dept_name, COUNT(*) FROM insp_item i
--       LEFT JOIN department d ON d.dept_id = i.module_code GROUP BY d.dept_name;

-- ============================================================
-- PostgreSQL（profile: postgres）
--   psql -U postgres -d inspect_stats -f docs/数据库迁移-删除模块表.sql
-- ============================================================

-- DROP TABLE IF EXISTS insp_module CASCADE;

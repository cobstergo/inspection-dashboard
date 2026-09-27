-- ============================================================
-- 迁移脚本：删除 op_report 的 cumulative_feedback 与 closure_rate 两列
-- ============================================================
--
-- 背景：这两列对应「运营对比分析」页面上的「累计反馈」「闭环率」两个指标，
--       它们的取值来自本库之外的反馈系统，一直没有数据源，恒为 NULL。
--       这两个指标已从接口与页面去掉，列也一并删除。
--
-- ⚠️ **必须先执行本脚本，再启动新版本应用。**
--    schema.sql 用的是 `CREATE TABLE IF NOT EXISTS`，它只会建表、
--    **不会给已存在的表删列**，所以老库里这两列不会自动消失。
--    不迁移也不会报错（新代码不再读写这两列），但表里会留下两个死列。
--
-- 执行前请先备份数据库文件。
--
-- ============================================================
-- SQLite（默认 profile）
--   sqlite3 inspect-stats-cloud/inspect_stats.db < docs/数据库迁移-删除运营报告冗余列.sql
-- ============================================================

-- SQLite 不支持直接 DROP COLUMN，需要「建新表 → 拷数据 → 换名」三步走
CREATE TABLE op_report_new (
    report_id           INTEGER PRIMARY KEY AUTOINCREMENT,
    stat_period         TEXT NOT NULL UNIQUE,
    target_user_count   INTEGER,
    covered_user_count  INTEGER NOT NULL,
    coverage_rate       REAL,
    week_active_count   INTEGER,
    usage_freq          REAL,
    created_time        TEXT
);

INSERT INTO op_report_new (report_id, stat_period, target_user_count, covered_user_count,
                           coverage_rate, week_active_count, usage_freq, created_time)
SELECT report_id, stat_period, target_user_count, covered_user_count,
       coverage_rate, week_active_count, usage_freq, created_time
FROM op_report;

DROP TABLE op_report;
ALTER TABLE op_report_new RENAME TO op_report;

VACUUM;

-- 校验：应只剩 8 列，且不含 cumulative_feedback / closure_rate
--   PRAGMA table_info(op_report);

-- ============================================================
-- PostgreSQL（profile: postgres）
--   psql -U postgres -d inspect_stats -f docs/数据库迁移-删除运营报告冗余列.sql
--   注意：PostgreSQL 不支持上面 SQLite 段的语法直接连跑，请改用下面这组语句
-- ============================================================

-- ALTER TABLE op_report DROP COLUMN IF EXISTS cumulative_feedback;
-- ALTER TABLE op_report DROP COLUMN IF EXISTS closure_rate;

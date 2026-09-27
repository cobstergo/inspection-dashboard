-- ============================================================
-- 迁移脚本：配合「上报只写提交记录表 + 后台自动统计」的数据逻辑
-- ============================================================
--
-- 本次数据逻辑调整带来两处表结构变化：
--
--   1. `insp_submit_record` 新增 `omrp_link` 列
--      —— 上报报文携带的 OMRP 链接现在落在提交记录上（原先只在 insp_item 上）
--
--   2. `op_report.target_user_count` 由 NOT NULL 改为可空
--      —— 目标人数是业务目标，无法从提交记录推出；自动统计时写 NULL 而不是编造 0
--
-- ⚠️ **必须先执行本脚本，再启动新版本应用。**
--    schema.sql 用的是 `CREATE TABLE IF NOT EXISTS`，它只会建表、**不会给已存在的表加列**，
--    也不会改变已有列的 NOT NULL 约束。
--
-- 📌 **后续变更**：本脚本重建 `op_report` 时仍带着 `cumulative_feedback` / `closure_rate`
--    两列（当时的结构），它们随后已由
--    [`数据库迁移-删除运营报告冗余列.sql`](./数据库迁移-删除运营报告冗余列.sql) 删除。
--    若两个脚本都要在老库上执行，**请按「本脚本 → 删列脚本」的顺序**；
--    在已经删过列的新库上**不要再跑本脚本**（它的 INSERT 会找不到这两列）。
--
-- 执行前请先备份数据库文件。
--
-- ============================================================
-- SQLite（默认 profile）
--   sqlite3 inspect-stats-cloud/inspect_stats.db < docs/数据库迁移-提交记录与运营报告.sql
-- ============================================================

-- 1) 提交记录表增加 omrp_link
ALTER TABLE insp_submit_record ADD COLUMN omrp_link TEXT;

-- 2) op_report.target_user_count 去掉 NOT NULL
--    SQLite 不支持直接修改列约束，需要「建新表 → 拷数据 → 换名」三步走
CREATE TABLE op_report_new (
    report_id           INTEGER PRIMARY KEY AUTOINCREMENT,
    stat_period         TEXT NOT NULL UNIQUE,
    target_user_count   INTEGER,
    covered_user_count  INTEGER NOT NULL,
    coverage_rate       REAL,
    week_active_count   INTEGER,
    usage_freq          REAL,
    cumulative_feedback INTEGER,
    closure_rate        REAL,
    created_time        TEXT
);

INSERT INTO op_report_new (report_id, stat_period, target_user_count, covered_user_count,
                           coverage_rate, week_active_count, usage_freq,
                           cumulative_feedback, closure_rate, created_time)
SELECT report_id, stat_period, target_user_count, covered_user_count,
       coverage_rate, week_active_count, usage_freq,
       cumulative_feedback, closure_rate, created_time
FROM op_report;

DROP TABLE op_report;
ALTER TABLE op_report_new RENAME TO op_report;

VACUUM;

-- 校验：
--   PRAGMA table_info(insp_submit_record);   -- 应能看到 omrp_link
--   PRAGMA table_info(op_report);            -- target_user_count 的 notnull 应为 0

-- ============================================================
-- PostgreSQL（profile: postgres）
--   psql -U postgres -d inspect_stats -f docs/数据库迁移-提交记录与运营报告.sql
--   注意：PostgreSQL 不支持上面 SQLite 段的语法直接连跑，请改用下面这组语句
-- ============================================================

-- ALTER TABLE insp_submit_record ADD COLUMN omrp_link VARCHAR(512);
-- ALTER TABLE op_report ALTER COLUMN target_user_count DROP NOT NULL;

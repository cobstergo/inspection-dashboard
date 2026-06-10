-- ============================================================
-- 巡检项统计运营系统 - 数据库建表脚本 (SQLite3)
-- 版本: v2.0
-- 数据库: SQLite 3
-- ============================================================

-- ============================================================
-- 6.1.1 主表：巡检生成记录
-- ============================================================
CREATE TABLE IF NOT EXISTS inspect_generation_records (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    track_id        TEXT    NOT NULL UNIQUE,
    inspect_id      TEXT    NOT NULL,
    request_id      TEXT    NOT NULL UNIQUE,

    -- 用户信息
    user_id         TEXT    NOT NULL,
    user_name       TEXT,
    team            TEXT,
    department      TEXT    NOT NULL,
    pdu             TEXT    NOT NULL,

    -- 巡检项信息
    inspect_type    TEXT    NOT NULL,
    inspect_target  TEXT    NOT NULL,
    target_friendly_name TEXT,
    category        TEXT    NOT NULL,
    omrp_address    TEXT    NOT NULL,
    responsibility_area TEXT NOT NULL,
    parameters      TEXT,

    -- 生成元信息
    template_name   TEXT,
    template_version TEXT,
    cli_version     TEXT,

    -- 来源信息
    client_id       TEXT    NOT NULL,
    source_ip       TEXT,
    hostname        TEXT,

    -- 代码产出
    code_lines      INTEGER NOT NULL DEFAULT 0,

    -- 时间 (ISO 8601 TEXT)
    generated_at    TEXT    NOT NULL,
    recorded_at     TEXT    NOT NULL DEFAULT (datetime('now'))
);

CREATE INDEX IF NOT EXISTS idx_igr_user_id ON inspect_generation_records (user_id);
CREATE INDEX IF NOT EXISTS idx_igr_team ON inspect_generation_records (team);
CREATE INDEX IF NOT EXISTS idx_igr_department ON inspect_generation_records (department);
CREATE INDEX IF NOT EXISTS idx_igr_pdu ON inspect_generation_records (pdu);
CREATE INDEX IF NOT EXISTS idx_igr_inspect_type ON inspect_generation_records (inspect_type);
CREATE INDEX IF NOT EXISTS idx_igr_category ON inspect_generation_records (category);
CREATE INDEX IF NOT EXISTS idx_igr_omrp_address ON inspect_generation_records (omrp_address);
CREATE INDEX IF NOT EXISTS idx_igr_responsibility_area ON inspect_generation_records (responsibility_area);
CREATE INDEX IF NOT EXISTS idx_igr_generated_at ON inspect_generation_records (generated_at);
CREATE INDEX IF NOT EXISTS idx_igr_team_generated ON inspect_generation_records (team, generated_at);
CREATE INDEX IF NOT EXISTS idx_igr_user_generated ON inspect_generation_records (user_id, generated_at);
CREATE INDEX IF NOT EXISTS idx_igr_omrp_generated ON inspect_generation_records (omrp_address, generated_at);
CREATE INDEX IF NOT EXISTS idx_igr_dept_pdu ON inspect_generation_records (department, pdu);

-- ============================================================
-- 6.1.2 用户表
-- ============================================================
CREATE TABLE IF NOT EXISTS users (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id         TEXT    NOT NULL UNIQUE,
    user_name       TEXT    NOT NULL,
    team            TEXT,
    department      TEXT,
    pdu             TEXT,
    email           TEXT,
    password_hash   TEXT    NOT NULL,
    role            TEXT    NOT NULL DEFAULT 'user',
    is_active       INTEGER NOT NULL DEFAULT 1,
    created_at      TEXT    NOT NULL DEFAULT (datetime('now')),
    updated_at      TEXT    NOT NULL DEFAULT (datetime('now'))
);

CREATE INDEX IF NOT EXISTS idx_users_team ON users (team);

-- ============================================================
-- 6.1.3 地端客户端表
-- ============================================================
CREATE TABLE IF NOT EXISTS clients (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    client_id       TEXT    NOT NULL UNIQUE,
    client_name     TEXT    NOT NULL,
    api_token       TEXT    NOT NULL,
    token_hash      TEXT    NOT NULL,
    status          TEXT    NOT NULL DEFAULT 'active',
    owner_user_id   TEXT,
    description     TEXT,
    last_seen_at    TEXT,
    created_at      TEXT    NOT NULL DEFAULT (datetime('now')),
    updated_at      TEXT    NOT NULL DEFAULT (datetime('now'))
);

CREATE INDEX IF NOT EXISTS idx_clients_token_hash ON clients (token_hash);
CREATE INDEX IF NOT EXISTS idx_clients_owner ON clients (owner_user_id);

-- ============================================================
-- 6.1.4 巡检类型字典表
-- ============================================================
CREATE TABLE IF NOT EXISTS inspect_types (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    type_code       TEXT    NOT NULL UNIQUE,
    display_name    TEXT    NOT NULL,
    category        TEXT    NOT NULL,
    description     TEXT,
    is_active       INTEGER NOT NULL DEFAULT 1,
    sort_order      INTEGER DEFAULT 0,
    created_at      TEXT    NOT NULL DEFAULT (datetime('now')),
    updated_at      TEXT    NOT NULL DEFAULT (datetime('now'))
);

CREATE INDEX IF NOT EXISTS idx_it_category ON inspect_types (category);

-- ============================================================
-- 6.1.5 日统计聚合表
-- ============================================================
CREATE TABLE IF NOT EXISTS stats_daily (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    stat_date       TEXT    NOT NULL UNIQUE,

    total_generations   INTEGER NOT NULL DEFAULT 0,
    total_code_lines    INTEGER NOT NULL DEFAULT 0,
    unique_users        INTEGER NOT NULL DEFAULT 0,
    unique_teams        INTEGER NOT NULL DEFAULT 0,
    unique_omrp         INTEGER NOT NULL DEFAULT 0,
    unique_types        INTEGER NOT NULL DEFAULT 0,
    unique_departments  INTEGER NOT NULL DEFAULT 0,
    unique_pdus         INTEGER NOT NULL DEFAULT 0,

    category_breakdown  TEXT,

    created_at      TEXT    NOT NULL DEFAULT (datetime('now')),
    updated_at      TEXT    NOT NULL DEFAULT (datetime('now'))
);

-- ============================================================
-- 初始数据：巡检类型字典
-- ============================================================
INSERT OR IGNORE INTO inspect_types (type_code, display_name, category, sort_order) VALUES
('disk_usage', '磁盘使用率检查', 'infrastructure', 1),
('cpu_load', 'CPU负载检查', 'infrastructure', 2),
('memory_usage', '内存使用率检查', 'infrastructure', 3),
('disk_io', '磁盘IO检查', 'infrastructure', 4),
('network_bandwidth', '网络带宽检查', 'infrastructure', 5),
('process_status', '进程状态检查', 'application', 10),
('service_status', '服务状态检查', 'application', 11),
('log_error_check', '日志错误检查', 'application', 12),
('http_status', 'HTTP状态检查', 'application', 13),
('port_check', '端口检查', 'application', 14),
('db_connection', '数据库连接检查', 'database', 20),
('db_replication_lag', '数据库主从延迟检查', 'database', 21),
('db_slow_query', '慢查询检查', 'database', 22),
('db_deadlock', '死锁检查', 'database', 23),
('mq_consumer_lag', '消息队列消费延迟', 'middleware', 30),
('redis_memory', 'Redis内存检查', 'middleware', 31),
('nginx_status', 'Nginx状态检查', 'middleware', 32),
('kafka_lag', 'Kafka消费延迟', 'middleware', 33),
('ping_check', 'Ping连通性检查', 'network', 40),
('dns_resolve', 'DNS解析检查', 'network', 41),
('ssl_expiry', 'SSL证书过期检查', 'network', 42),
('tcp_connect', 'TCP连接检查', 'network', 43),
('file_permission', '文件权限检查', 'security', 50),
('sudo_log_check', 'Sudo日志检查', 'security', 51),
('ssh_brute_force', 'SSH暴力破解检测', 'security', 52),
('firewalld_status', '防火墙状态检查', 'security', 53);

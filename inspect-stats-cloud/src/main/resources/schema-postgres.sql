-- ============================================================
-- 巡检项统计运营系统 - 数据库建表脚本 (PostgreSQL)
-- 版本: v2.0
-- 数据库: PostgreSQL 12+
-- ============================================================

-- 先手动创建数据库: CREATE DATABASE inspect_stats ENCODING 'UTF8';

-- ============================================================
-- 6.1.1 主表：巡检生成记录
-- ============================================================
CREATE TABLE IF NOT EXISTS inspect_generation_records (
    id              BIGSERIAL PRIMARY KEY,
    track_id        VARCHAR(64)     NOT NULL UNIQUE,
    inspect_id      VARCHAR(128)    NOT NULL,
    request_id      VARCHAR(64)     NOT NULL UNIQUE,

    user_id         VARCHAR(128)    NOT NULL,
    user_name       VARCHAR(128),
    team            VARCHAR(128),
    department      VARCHAR(128)    NOT NULL,
    pdu             VARCHAR(128)    NOT NULL,

    inspect_type    VARCHAR(64)     NOT NULL,
    inspect_target  VARCHAR(256)    NOT NULL,
    target_friendly_name VARCHAR(256),
    category        VARCHAR(32)     NOT NULL,
    omrp_address    VARCHAR(512)    NOT NULL,
    responsibility_area VARCHAR(128) NOT NULL,
    parameters      TEXT,

    template_name   VARCHAR(128),
    template_version VARCHAR(16),
    cli_version     VARCHAR(16),

    client_id       VARCHAR(128)    NOT NULL,
    source_ip       VARCHAR(45),
    hostname        VARCHAR(256),

    code_lines      INT             NOT NULL DEFAULT 0,

    generated_at    TIMESTAMP       NOT NULL,
    recorded_at     TIMESTAMP       NOT NULL DEFAULT NOW()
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
    id              BIGSERIAL PRIMARY KEY,
    user_id         VARCHAR(128)    NOT NULL UNIQUE,
    user_name       VARCHAR(128)    NOT NULL,
    team            VARCHAR(128),
    department      VARCHAR(128),
    pdu             VARCHAR(128),
    email           VARCHAR(256),
    password_hash   VARCHAR(256)    NOT NULL,
    role            VARCHAR(32)     NOT NULL DEFAULT 'user',
    is_active       BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP       NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP       NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_users_team ON users (team);

-- ============================================================
-- 6.1.3 地端客户端表
-- ============================================================
CREATE TABLE IF NOT EXISTS clients (
    id              BIGSERIAL PRIMARY KEY,
    client_id       VARCHAR(128)    NOT NULL UNIQUE,
    client_name     VARCHAR(256)    NOT NULL,
    api_token       VARCHAR(512)    NOT NULL,
    token_hash      VARCHAR(64)     NOT NULL,
    status          VARCHAR(32)     NOT NULL DEFAULT 'active',
    owner_user_id   VARCHAR(128),
    description     VARCHAR(512),
    last_seen_at    TIMESTAMP,
    created_at      TIMESTAMP       NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP       NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_clients_token_hash ON clients (token_hash);
CREATE INDEX IF NOT EXISTS idx_clients_owner ON clients (owner_user_id);

-- ============================================================
-- 6.1.4 巡检类型字典表
-- ============================================================
CREATE TABLE IF NOT EXISTS inspect_types (
    id              BIGSERIAL PRIMARY KEY,
    type_code       VARCHAR(64)     NOT NULL UNIQUE,
    display_name    VARCHAR(128)    NOT NULL,
    category        VARCHAR(32)     NOT NULL,
    description     VARCHAR(512),
    is_active       BOOLEAN         NOT NULL DEFAULT TRUE,
    sort_order      INT             DEFAULT 0,
    created_at      TIMESTAMP       NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP       NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_it_category ON inspect_types (category);

-- ============================================================
-- 6.1.5 日统计聚合表
-- ============================================================
CREATE TABLE IF NOT EXISTS stats_daily (
    id              BIGSERIAL PRIMARY KEY,
    stat_date       DATE            NOT NULL UNIQUE,

    total_generations   INT         NOT NULL DEFAULT 0,
    total_code_lines    INT         NOT NULL DEFAULT 0,
    unique_users        INT         NOT NULL DEFAULT 0,
    unique_teams        INT         NOT NULL DEFAULT 0,
    unique_omrp         INT         NOT NULL DEFAULT 0,
    unique_types        INT         NOT NULL DEFAULT 0,
    unique_departments  INT         NOT NULL DEFAULT 0,
    unique_pdus         INT         NOT NULL DEFAULT 0,

    category_breakdown  JSONB,

    created_at      TIMESTAMP       NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP       NOT NULL DEFAULT NOW()
);

-- ============================================================
-- 初始数据：巡检类型字典
-- ============================================================
INSERT INTO inspect_types (type_code, display_name, category, sort_order) VALUES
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
('firewalld_status', '防火墙状态检查', 'security', 53)
ON CONFLICT (type_code) DO NOTHING;

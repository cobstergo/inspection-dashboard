# inspect-cli — 巡检项生成与上报工具

地端子系统 CLI 工具，用于生成标准化的巡检 Python 脚本，并在生成过程中向云端上报统计数据。

## 安装

```bash
cd inspect-cli
pip install -e .
```

## 快速开始

```bash
# 1. 初始化配置
inspect-cli config init

# 2. 设置 API Token
inspect-cli login --token <your-api-token>

# 3. 生成巡检脚本并上报
inspect-cli generate \
  --type disk_usage \
  --target web-server-01 \
  --category infrastructure \
  --omrp http://10.0.1.50:8080 \
  --responsibility zhang.san \
  --threshold 80 \
  --output ./inspects
```

## 命令列表

| 命令 | 说明 |
|------|------|
| `generate` | 生成巡检 Python 脚本并上报 |
| `flush` | 批量补传离线队列数据 |
| `config init` | 初始化配置文件 |
| `config show` | 查看当前配置 |
| `login` | 设置 API Token |
| `add-template` | 添加自定义巡检模板 |

## 支持的巡检类型

| 类型 | 模板文件 | 说明 |
|------|---------|------|
| `disk_usage` | disk_usage.py.j2 | 磁盘使用率检查 |
| `port_check` | port_check.py.j2 | 端口可达性检查 |
| `process_status` | process_status.py.j2 | 进程运行状态检查 |
| `http_status` | http_status.py.j2 | HTTP 端点状态检查 |
| `ping_check` | ping_check.py.j2 | 网络连通性检查 |
| `db_connection` | db_connection.py.j2 | 数据库连接检查 |

## 离线模式

网络不通时，上报数据自动缓存到 `~/.inspect-cli/pending_reports/`。
联网后运行 `inspect-cli flush` 批量补传。

## 环境变量

所有配置项均可通过环境变量覆盖（前缀 `INSPECT_`）：

| 变量 | 对应配置 |
|------|---------|
| `INSPECT_CLOUD_URL` | cloud_url |
| `INSPECT_CLIENT_ID` | client_id |
| `INSPECT_API_TOKEN` | api_token |
| `INSPECT_USER_ID` | user_id |
| `INSPECT_DEPARTMENT` | department |
| `INSPECT_PDU` | pdu |

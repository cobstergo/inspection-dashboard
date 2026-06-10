# Postman 调试文件

本目录包含 inspect-stats-cloud API 的 Postman 调试文件。

## 文件说明

| 文件 | 说明 |
|------|------|
| `inspect-stats-cloud.postman_collection.json` | API 接口集合 |
| `inspect-stats-cloud-local.postman_environment.json` | 本地开发环境变量 |

## 快速开始

### 1. 导入 Postman

- 打开 Postman
- 点击 **Import** → 选择两个 JSON 文件
- 或在 Postman 中 **File → Import** 拖入文件

### 2. 配置环境变量

导入后，在环境变量中设置:

```
base_url: http://localhost:8080    (服务地址)
base64_credentials: <your_value>   (Base64 编码的 clientId:apiKey)
```

**生成 base64_credentials 的方法：**

```bash
# Linux/Mac
echo -n "my-client:my-api-key" | base64

# Windows PowerShell
[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("my-client:my-api-key"))
```

### 3. 使用流程

1. 选择环境: **Inspect Stats - Local Dev**
2. 先执行 **Auth → POST /api/v1/auth/token** 获取 Token
   - Token 会自动存入环境变量 `access_token`
   - 其他接口会自动携带 Bearer Token
3. 开始调试其他接口

## API 接口概览 (15 个)

### Auth (1)
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | /api/v1/auth/token | 获取 JWT Token (Basic Auth) |

### Inspect Report (2)
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | /api/v1/inspect/report | 单条巡检上报 |
| POST | /api/v1/inspect/report/batch | 批量上报 |

### Stats (12)
| 方法 | 路径 | 说明 |
|------|------|------|
| GET | /api/v1/stats/summary | 总体概览 |
| GET | /api/v1/stats/by-user | 用户排名 |
| GET | /api/v1/stats/by-type | 类型分布 |
| GET | /api/v1/stats/by-omrp | OMRP 实例统计 |
| GET | /api/v1/stats/by-department | 部门统计 |
| GET | /api/v1/stats/by-pdu | PDU 统计 |
| GET | /api/v1/stats/by-responsibility | 责任田统计 |
| GET | /api/v1/stats/by-team | 团队统计 |
| GET | /api/v1/stats/trend | 趋势图 |
| GET | /api/v1/stats/detail | 明细分页查询 |

## 认证说明

1. **获取 Token**: POST /api/v1/auth/token
   - Header: `Authorization: Basic base64(clientId:apiKey)`
   - 响应: `{ access_token, expires_in: 86400, token_type: "Bearer" }`

2. **调用业务接口**: 所有其他接口
   - Header: `Authorization: Bearer <access_token>`
   - Header: `X-Request-ID: <uuid>` (上报接口必须)

## 响应格式

所有接口统一使用 `ApiResponse<T>` 包装：

```json
{
  "code": 0,        // 0=成功, 非0=失败
  "message": "ok",
  "data": { ... }   // 具体数据
}
```

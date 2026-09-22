# ============================================
# 巡检项统计系统 API 测试命令
# ============================================

# 单条上报
curl -X POST http://localhost:8080/api/v1/inspect/report \
  -H "Content-Type: application/json" \
  -H "X-Request-ID: req-$(date +%s)-001" \.
  -H "X-Client-ID: client-bj-01" \
  -d @sample-report.json

# 批量上报
curl -X POST http://localhost:8080/api/v1/inspect/report/batch \
  -H "Content-Type: application/json" \
  -H "X-Request-ID: req-batch-$(date +%s)" \
  -H "X-Client-ID: client-bj-01" \
  -d @sample-batch-report.json

# 总体概览
curl "http://localhost:8080/api/v1/stats/summary"

# 用户排名 Top10
curl "http://localhost:8080/api/v1/stats/by-user?top_n=10"

# 类型分布
curl "http://localhost:8080/api/v1/stats/by-type"

# OMRP 统计 Top5
curl "http://localhost:8080/api/v1/stats/by-omrp?top_n=5"

# 部门统计
curl "http://localhost:8080/api/v1/stats/by-department"

# PDU 统计
curl "http://localhost:8080/api/v1/stats/by-pdu"

# 团队统计
curl "http://localhost:8080/api/v1/stats/by-team"

# 责任田统计
curl "http://localhost:8080/api/v1/stats/by-responsibility"

# 趋势 (指定日期范围)
curl "http://localhost:8080/api/v1/stats/trend?granularity=day&start_date=2026-05-01&end_date=2026-06-09"

# 明细查询
curl "http://localhost:8080/api/v1/stats/detail?page=1&page_size=20&user_id=zhang.san"

# 多条件明细
curl "http://localhost:8080/api/v1/stats/detail?page=1&page_size=20&type=disk_usage&category=infrastructure"

# ============================================
# SQL 查询接口
# ============================================

# 用户排名查询
curl -X POST http://localhost:8080/api/v1/query/execute \
  -H "Content-Type: application/json" \
  -d '{"sql":"SELECT user_id, user_name, team, COUNT(*) AS cnt FROM inspect_generation_records GROUP BY user_id ORDER BY cnt DESC","max_rows":10}'

# 类型分布查询
curl -X POST http://localhost:8080/api/v1/query/execute \
  -H "Content-Type: application/json" \
  -d '{"sql":"SELECT inspect_type, category, COUNT(*) AS cnt FROM inspect_generation_records GROUP BY inspect_type, category ORDER BY cnt DESC","max_rows":20}'

# 部门统计查询
curl -X POST http://localhost:8080/api/v1/query/execute \
  -H "Content-Type: application/json" \
  -d '{"sql":"SELECT department, COUNT(*) AS cnt, SUM(code_lines) AS total_lines FROM inspect_generation_records GROUP BY department ORDER BY cnt DESC","max_rows":10}'

# 最近7天趋势
curl -X POST http://localhost:8080/api/v1/query/execute \
  -H "Content-Type: application/json" \
  -d '{"sql":"SELECT DATE(generated_at) AS dt, COUNT(*) AS cnt FROM inspect_generation_records WHERE generated_at >= date('\''now'\'','\''-7 days'\'') GROUP BY dt ORDER BY dt"}'

# 明细查询（使用文件）
curl -X POST http://localhost:8080/api/v1/query/execute \
  -H "Content-Type: application/json" \
  -d @sample-query.json

# ① 单条上报（正常）
curl -X POST http://localhost:8080/api/v1/inspect/report \
  -H "Content-Type: application/json" \
  -H "X-Request-ID: req-20260921-001" \
  -H "X-Client-ID: client-bj-01" \
  -d '{
    "reporter": { "user_id": "zhang.san" },
    "inspect_item": {
      "inspect_id": "INS-WL-9001",
      "type": "disk_usage",
      "target": "web-server-01",
      "target_friendly_name": "Web服务器磁盘使用率",
      "category": "infrastructure",
      "omrp_address": "http://10.0.1.50:8080",
      "responsibility_area": "zhang.san"
    },
    "generation": {
      "generated_at": "2026-09-21T10:00:00+08:00",
      "code_lines": 85,
      "template_name": "disk_usage",
      "template_version": "V200R001",
      "cli_version": "2.1.0",
      "source_ip": "10.53.68.68",
      "hostname": "ops-bj-04"
    }
  }'

# ② 幂等验证：同一条命令再执行一次 → is_duplicate 变 true
# ③ 缺头验证：去掉 -H "X-Request-ID" 那行 → {"code":1001,...}
# ④ 批量上报
curl -X POST http://localhost:8080/api/v1/inspect/report/batch \
  -H "Content-Type: application/json" \
  -H "X-Request-ID: batch-20260921-001" \
  -H "X-Client-ID: client-sh-01" \
  -d '{"reports":[ {第一条报文}, {第二条报文} ]}'

# ============================================
# 巡检项统计系统 API 测试命令
# ============================================

# 单条上报
curl -X POST http://localhost:8080/api/v1/inspect/report \
  -H "Content-Type: application/json" \
  -H "X-Request-ID: req-$(date +%s)-001" \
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

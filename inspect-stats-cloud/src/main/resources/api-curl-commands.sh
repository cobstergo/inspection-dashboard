# ============================================
# 巡检项统计系统 API 测试命令
# ============================================

# 单条上报
curl -X POST http://localhost:8080/api/v1/inspect/report \
  -H "Content-Type: application/json" \
  -H "X-Request-ID: req-$(date +%s)-001" \
  -H "X-Client-ID: client-bj-01" \
  -d @sample-report.json

# 单条上报（最小报文）
# 入库只需要「工号 + 巡检项ID + OMRP 链接」；generation 可以给空对象。
# 注意 generation 本身不能缺省：
#   - generated_at 缺省时退化为服务端当前时间
#   - code_lines   缺省时不校验（入库也不使用，代码行数取自巡检项目录）
# 上报的巡检项若不在目录里，会自动登记一条 status='unregistered' 的占位记录。
curl -X POST http://localhost:8080/api/v1/inspect/report \
  -H "Content-Type: application/json" \
  -H "X-Request-ID: req-$(date +%s)-002" \
  -H "X-Client-ID: client-bj-01" \
  -d '{
    "reporter": { "user_id": "zhang.san" },
    "inspect_item": {
      "inspect_id": "INS-WL-0012",
      "type": "disk_usage",
      "target": "web-server-01",
      "category": "infrastructure",
      "omrp_address": "http://10.0.1.50:8080",
      "responsibility_area": "zhang.san"
    },
    "generation": {}
  }'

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

# 提交人排行查询
curl -X POST http://localhost:8080/api/v1/query/execute \
  -H "Content-Type: application/json" \
  -d '{"sql":"SELECT emp_no, COUNT(*) AS cnt FROM insp_submit_record GROUP BY emp_no ORDER BY cnt DESC","max_rows":10}'

# 产品类型分布查询
curl -X POST http://localhost:8080/api/v1/query/execute \
  -H "Content-Type: application/json" \
  -d '{"sql":"SELECT product_type, COUNT(*) AS cnt FROM insp_item GROUP BY product_type ORDER BY cnt DESC","max_rows":20}'

# 模块代码量查询
curl -X POST http://localhost:8080/api/v1/query/execute \
  -H "Content-Type: application/json" \
  -d '{"sql":"SELECT d.dept_name AS module_name, COUNT(*) AS cnt, SUM(i.code_lines) AS total_lines FROM insp_item i LEFT JOIN department d ON d.dept_id = i.module_code GROUP BY d.dept_name ORDER BY cnt DESC","max_rows":10}'

# 最近7天提交趋势
curl -X POST http://localhost:8080/api/v1/query/execute \
  -H "Content-Type: application/json" \
  -d '{"sql":"SELECT SUBSTR(submit_time,1,10) AS dt, COUNT(*) AS cnt FROM insp_submit_record WHERE submit_time >= date('\''now'\'','\''-7 days'\'') GROUP BY dt ORDER BY dt"}'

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

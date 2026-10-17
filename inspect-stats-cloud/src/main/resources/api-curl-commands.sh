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

# ============================================
# 看板查询接口（对应四个页签）
# ============================================

# 页签一：巡检项统计（KPI + 各图表数据集）
#   range 只支持 7 / 14 / 30 / 90；product_type 可省略表示全部
curl "http://localhost:8080/api/v1/stats/overview?range=14"
curl "http://localhost:8080/api/v1/stats/overview?range=30&product_type=%E5%88%86%E5%B8%83%E5%BC%8F"

# 页签二：运营对比分析（最近两个统计期间的环比）
curl "http://localhost:8080/api/v1/stats/ops-comparison"

# 提交人排行：dim = week / month / quarter
curl "http://localhost:8080/api/v1/stats/top-submitters?dim=week&limit=10"

# 页签三：巡检项基本信息（分页明细）
curl "http://localhost:8080/api/v1/items?page=1&page_size=20"
curl "http://localhost:8080/api/v1/items?page=1&page_size=20&keyword=INS-WL&sort_by=dept_name&sort_dir=asc"

# 页签四：最新更新的巡检项（默认近 14 天，按提交时间倒序）
curl "http://localhost:8080/api/v1/items/recent?page=1&page_size=20"
curl "http://localhost:8080/api/v1/items/recent?page=1&page_size=20&start_date=2026-01-01&end_date=2026-12-31"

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

# 部门代码量查询（巡检项所属部门就是 insp_item.dept_name，没有部门维度表可 JOIN）
curl -X POST http://localhost:8080/api/v1/query/execute \
  -H "Content-Type: application/json" \
  -d '{"sql":"SELECT dept_name, COUNT(*) AS cnt, SUM(code_lines) AS total_lines FROM insp_item GROUP BY dept_name ORDER BY cnt DESC","max_rows":10}'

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

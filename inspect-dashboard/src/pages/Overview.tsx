import React, { useEffect, useState } from 'react';
import { Card, DatePicker, Row, Col } from 'antd';
import {
  FileTextOutlined, UserOutlined, CodeOutlined,
  CloudServerOutlined, AppstoreOutlined, ClockCircleOutlined,
} from '@ant-design/icons';
import KPICard from '../components/KPICard';
import EChart from '../components/EChart';
import DetailTable from '../components/DetailTable';
import {
  fetchSummary, fetchTrend, fetchByType, fetchByUser, fetchDetail,
  KPIData, TrendPoint, TypeStatItem, UserRankItem, DetailRecord,
  defaultDateRange,
} from '../api/stats';
import dayjs from 'dayjs';

const { RangePicker } = DatePicker;

const Overview: React.FC = () => {
  const [loading, setLoading] = useState(true);
  const [kpi, setKpi] = useState<KPIData | null>(null);
  const [trend, setTrend] = useState<TrendPoint[]>([]);
  const [types, setTypes] = useState<TypeStatItem[]>([]);
  const [users, setUsers] = useState<UserRankItem[]>([]);
  const [details, setDetails] = useState<DetailRecord[]>([]);
  const [detailTotal, setDetailTotal] = useState(0);
  const [dateRange, setDateRange] = useState<[string, string]>([
    dayjs().subtract(30, 'day').format('YYYY-MM-DD'),
    dayjs().format('YYYY-MM-DD'),
  ]);

  const loadAll = async (start: string, end: string) => {
    setLoading(true);
    const params = { start_date: start, end_date: end };
    try {
      const [k, t, tp, u, d] = await Promise.all([
        fetchSummary(params),
        fetchTrend(params),
        fetchByType(params),
        fetchByUser({ ...params, top_n: 15 }),
        fetchDetail({ ...params, page: 1, page_size: 10 }),
      ]);
      setKpi(k);
      setTrend(t.points);
      setTypes(tp.types);
      setUsers(u.ranking);
      setDetails(d.records);
      setDetailTotal(d.total);
    } catch (e) {
      console.error(e);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { loadAll(dateRange[0], dateRange[1]); }, [dateRange]);

  // 趋势图配置
  const trendOption = {
    tooltip: { trigger: 'axis' },
    legend: { data: ['生成量', '活跃用户'], bottom: 0 },
    grid: { left: 40, right: 40, top: 20, bottom: 30 },
    xAxis: { type: 'category', data: trend.map((p) => p.date.slice(5)), axisLabel: { fontSize: 11 } },
    yAxis: { type: 'value' },
    series: [
      { name: '生成量', type: 'bar', data: trend.map((p) => p.count), itemStyle: { borderRadius: [4, 4, 0, 0] } },
      { name: '活跃用户', type: 'line', data: trend.map((p) => p.unique_users),
        smooth: true, lineStyle: { width: 2 }, symbol: 'circle', symbolSize: 4 },
    ],
  };

  // 类型分布
  const typeOption = {
    tooltip: { trigger: 'item' },
    legend: { orient: 'vertical', right: 10, top: 'center', textStyle: { fontSize: 11 } },
    series: [{
      type: 'pie', radius: ['50%', '75%'], center: ['40%', '50%'],
      label: { show: false },
      data: types.slice(0, 8).map((t) => ({ name: t.type, value: t.count })),
      emphasis: { scaleSize: 8 },
    }],
  };

  // 用户排名
  const userOption = {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 120, right: 40, top: 10, bottom: 20 },
    xAxis: { type: 'value' },
    yAxis: {
      type: 'category',
      data: users.slice(0, 10).map((u) => u.user_name || u.user_id).reverse(),
      axisLabel: { fontSize: 11 },
      inverse: true,
    },
    series: [{
      type: 'bar', data: users.slice(0, 10).map((u) => u.count).reverse(),
      itemStyle: { borderRadius: [0, 4, 4, 0], color: '#3b82f6' },
      label: { show: true, position: 'right', fontSize: 11 },
    }],
  };

  return (
    <div>
      {/* 时间选择器 */}
      <div style={{ marginBottom: 20, display: 'flex', justifyContent: 'flex-end' }}>
        <RangePicker
          defaultValue={[dayjs().subtract(30, 'day'), dayjs()]}
          onChange={(dates) => {
            if (dates?.[0] && dates?.[1]) {
              setDateRange([dates[0].format('YYYY-MM-DD'), dates[1].format('YYYY-MM-DD')]);
            }
          }}
        />
      </div>

      {/* KPI 卡片 */}
      <div className="kpi-grid">
        <KPICard title="总巡检生成量" value={kpi?.total_generations ?? '-'}
          icon={<FileTextOutlined />} color="#3b82f6" loading={loading}
          change={{ value: 12, isUp: true }} />
        <KPICard title="活跃用户数" value={kpi?.active_users ?? '-'}
          icon={<UserOutlined />} color="#10b981" loading={loading}
          change={{ value: 5, isUp: true }} />
        <KPICard title="累计代码行数" value={kpi?.total_code_lines?.toLocaleString() ?? '-'}
          icon={<CodeOutlined />} color="#8b5cf6" loading={loading} />
        <KPICard title="活跃 OMRP 数" value={kpi?.active_omrp_instances ?? '-'}
          icon={<CloudServerOutlined />} color="#f97316" loading={loading} />
        <KPICard title="巡检类型数" value={kpi?.inspect_types_count ?? '-'}
          icon={<AppstoreOutlined />} color="#06b6d4" loading={loading} />
        <KPICard title="人均代码行数" value={kpi?.avg_code_lines?.toFixed(1) ?? '-'}
          icon={<ClockCircleOutlined />} color="#ef4444" loading={loading} />
      </div>

      {/* 图表区 */}
      <div className="chart-grid">
        <Card title="生成趋势 (近30天)" size="small">
          <EChart option={trendOption} height={300} loading={loading} />
        </Card>
        <Card title="巡检类型分布" size="small">
          <EChart option={typeOption} height={300} loading={loading} />
        </Card>
      </div>

      <div className="chart-grid-2">
        <Card title="用户贡献排名 TOP10" size="small">
          <EChart option={userOption} height={320} loading={loading} />
        </Card>
        <Card title="最近生成明细" size="small">
          <DetailTable
            data={details} total={detailTotal} loading={loading}
            page={1} pageSize={10}
            onPageChange={() => {}}
          />
        </Card>
      </div>
    </div>
  );
};

export default Overview;

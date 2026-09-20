import React, { useEffect, useState } from 'react';
import { Alert, Card, Col, Row, Segmented, Space, Typography } from 'antd';
import {
  AppstoreOutlined, CheckCircleOutlined, TagsOutlined, TeamOutlined, CodeOutlined,
} from '@ant-design/icons';
import type { EChartsOption } from 'echarts';
import KPICard from '../components/KPICard';
import EChart from '../components/EChart';
import { fetchOverview, RANGE_OPTIONS } from '../api/inspect';
import type { DailySeries, InspectOverview, NameValue, QuarterPoint } from '../api/inspect';

const PALETTE = ['#3b82f6', '#12b76a', '#f79009', '#7c3aed', '#0ea5e9', '#f04438', '#34d399', '#a78bfa'];

/** 横向条形图：部门 / 版本 / 模块共用 */
const horizontalBarOption = (data: NameValue[], color: string): EChartsOption => {
  const reversed = [...data].reverse();
  return {
    grid: { left: 8, right: 48, top: 8, bottom: 8, containLabel: true },
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    xAxis: {
      type: 'value',
      splitLine: { lineStyle: { type: 'dashed', color: '#eef1f8' } },
      axisLabel: { color: '#8c8c8c' },
    },
    yAxis: {
      type: 'category',
      data: reversed.map((d) => d.name),
      axisTick: { show: false },
      axisLine: { lineStyle: { color: '#e7ebf3' } },
      axisLabel: { color: '#4d5a72' },
    },
    series: [{
      type: 'bar',
      data: reversed.map((d) => d.value),
      barMaxWidth: 18,
      itemStyle: { color, borderRadius: [0, 4, 4, 0] },
      label: { show: true, position: 'right', color: '#8c8c8c' },
    }],
  };
};

/** 各产品领域巡检项数量 —— 环形图 */
const donutOption = (data: NameValue[]): EChartsOption => ({
  color: PALETTE,
  tooltip: { trigger: 'item', formatter: '{b}: {c} 项 ({d}%)' },
  legend: { bottom: 0, icon: 'circle', textStyle: { color: '#4d5a72' } },
  series: [{
    type: 'pie',
    radius: ['45%', '70%'],
    center: ['50%', '44%'],
    avoidLabelOverlap: true,
    itemStyle: { borderColor: '#fff', borderWidth: 2 },
    label: { formatter: '{b}\n{d}%', color: '#4d5a72' },
    data: data.map((d) => ({ name: d.name, value: d.value })),
  }],
});

/** 各产品领域巡检项数量 —— 纵向柱状图 */
const verticalBarOption = (data: NameValue[]): EChartsOption => ({
  grid: { left: 8, right: 16, top: 20, bottom: 8, containLabel: true },
  tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
  xAxis: {
    type: 'category',
    data: data.map((d) => d.name),
    axisTick: { show: false },
    axisLabel: { color: '#4d5a72' },
  },
  yAxis: {
    type: 'value',
    splitLine: { lineStyle: { type: 'dashed', color: '#eef1f8' } },
    axisLabel: { color: '#8c8c8c' },
  },
  series: [{
    type: 'bar',
    barMaxWidth: 44,
    label: { show: true, position: 'top', color: '#8c8c8c' },
    data: data.map((d, i) => ({
      value: d.value,
      itemStyle: { color: PALETTE[i % PALETTE.length], borderRadius: [4, 4, 0, 0] },
    })),
  }],
});

/** 每日巡检项更新数量 —— 面积图（本期）+ 上期虚线对比 */
const dailyOption = (daily: DailySeries): EChartsOption => ({
  grid: { left: 8, right: 16, top: 28, bottom: 8, containLabel: true },
  tooltip: { trigger: 'axis' },
  legend: { right: 0, top: 0, icon: 'roundRect', textStyle: { color: '#4d5a72' } },
  xAxis: {
    type: 'category',
    boundaryGap: false,
    data: daily.current.map((d) => d.label),
    axisTick: { show: false },
    axisLabel: { color: '#8c8c8c' },
  },
  yAxis: {
    type: 'value',
    splitLine: { lineStyle: { type: 'dashed', color: '#eef1f8' } },
    axisLabel: { color: '#8c8c8c' },
  },
  series: [
    {
      name: '本期',
      type: 'line',
      smooth: true,
      showSymbol: false,
      data: daily.current.map((d) => d.count),
      itemStyle: { color: '#3b82f6' },
      lineStyle: { width: 2 },
      areaStyle: { color: 'rgba(59,130,246,0.16)' },
    },
    {
      name: '上期',
      type: 'line',
      smooth: true,
      showSymbol: false,
      data: daily.previous.map((d) => d.count),
      itemStyle: { color: '#c7d2e5' },
      lineStyle: { width: 2, type: 'dashed' },
    },
  ],
});

/** 季度巡检项统计 —— 柱状（新增）+ 折线（活跃巡检项） */
const quarterOption = (quarters: QuarterPoint[]): EChartsOption => ({
  grid: { left: 8, right: 16, top: 34, bottom: 8, containLabel: true },
  tooltip: { trigger: 'axis' },
  legend: { right: 0, top: 0, icon: 'roundRect', textStyle: { color: '#4d5a72' } },
  xAxis: {
    type: 'category',
    data: quarters.map((q) => q.quarter),
    axisTick: { show: false },
    axisLabel: { color: '#8c8c8c' },
  },
  yAxis: [
    {
      type: 'value',
      name: '新增',
      splitLine: { lineStyle: { type: 'dashed', color: '#eef1f8' } },
      axisLabel: { color: '#8c8c8c' },
    },
    {
      type: 'value',
      name: '活跃',
      splitLine: { show: false },
      axisLabel: { color: '#8c8c8c' },
    },
  ],
  series: [
    {
      name: '季度新增',
      type: 'bar',
      barMaxWidth: 28,
      data: quarters.map((q) => q.added),
      itemStyle: { color: '#3b82f6', borderRadius: [4, 4, 0, 0] },
    },
    {
      name: '活跃巡检项',
      type: 'line',
      yAxisIndex: 1,
      smooth: true,
      data: quarters.map((q) => q.active_count),
      itemStyle: { color: '#12b76a' },
      lineStyle: { width: 2 },
    },
  ],
});

const ChartCard: React.FC<{ title: string; children: React.ReactNode }> = ({ title, children }) => (
  <Card size="small" title={title} style={{ borderRadius: 8, height: '100%' }}>
    {children}
  </Card>
);

/**
 * 页签一「巡检项统计」：KPI 卡片 + 7 张分布/趋势图。
 * 对应 docs/巡检统计运营看板设计文档.md 第 4 章。
 */
const InspectStats: React.FC = () => {
  const [range, setRange] = useState(14);
  const [data, setData] = useState<InspectOverview | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    fetchOverview(range)
      .then((res) => { if (!cancelled) setData(res); })
      .catch((e: Error) => { if (!cancelled) setError(e.message); })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
  }, [range]);

  const kpi = data?.kpi;

  return (
    <div>
      <div style={{
        display: 'flex', justifyContent: 'space-between', alignItems: 'center',
        flexWrap: 'wrap', gap: 12, marginBottom: 16,
      }}>
        <Typography.Text type="secondary">
          巡检项全生命周期统计 · 数据每日更新
        </Typography.Text>
        <Space>
          <Typography.Text type="secondary">时间范围</Typography.Text>
          <Segmented value={range} onChange={(v) => setRange(Number(v))} options={RANGE_OPTIONS} />
        </Space>
      </div>

      {error && <Alert type="error" showIcon message="数据加载失败" description={error} style={{ marginBottom: 16 }} />}

      <div className="kpi-grid">
        <KPICard
          title="当前库上总巡检项数量"
          value={kpi?.total_items ?? 0}
          suffix="项"
          icon={<AppstoreOutlined />}
          color="#3b82f6"
          loading={loading}
        />
        <KPICard
          title="活跃巡检项数目"
          value={kpi?.active_items ?? 0}
          suffix="项"
          sub={kpi ? `占比 ${kpi.active_rate}%` : undefined}
          icon={<CheckCircleOutlined />}
          color="#12b76a"
          loading={loading}
        />
        <KPICard
          title="涉及产品领域"
          value={kpi?.product_type_count ?? 0}
          suffix="类"
          icon={<TagsOutlined />}
          color="#f79009"
          loading={loading}
        />
        <KPICard
          title="涉及部门"
          value={kpi?.department_count ?? 0}
          suffix="个"
          icon={<TeamOutlined />}
          color="#7c3aed"
          loading={loading}
        />
        <KPICard
          title="巡检项代码量"
          value={kpi ? (kpi.total_code_lines / 10000).toFixed(1) : '0.0'}
          suffix="万行"
          sub={kpi ? `均 ${kpi.avg_code_lines.toLocaleString()} 行/项` : undefined}
          icon={<CodeOutlined />}
          color="#f04438"
          loading={loading}
        />
      </div>

      <div className="chart-grid-2">
        <ChartCard title="各产品领域巡检项数量 · 分布">
          <EChart height={300} loading={loading} option={donutOption(data?.product_types ?? [])} />
        </ChartCard>
        <ChartCard title="各产品领域巡检项数量">
          <EChart height={300} loading={loading} option={verticalBarOption(data?.product_types ?? [])} />
        </ChartCard>
      </div>

      <div className="chart-grid">
        <ChartCard title={`每日巡检项更新数量 · 近 ${data?.daily.range_days ?? range} 天`}>
          <EChart
            height={300}
            loading={loading}
            option={dailyOption(data?.daily ?? { range_days: range, current: [], previous: [] })}
          />
        </ChartCard>
        <ChartCard title="各部门巡检项数量 · Top8">
          <EChart height={300} loading={loading} option={horizontalBarOption(data?.departments ?? [], '#7c3aed')} />
        </ChartCard>
      </div>

      <div className="chart-grid">
        <ChartCard title="季度巡检项统计">
          <EChart height={300} loading={loading} option={quarterOption(data?.quarters ?? [])} />
        </ChartCard>
        <ChartCard title="对应巡检项版本">
          <EChart height={300} loading={loading} option={horizontalBarOption(data?.versions ?? [], '#0ea5e9')} />
        </ChartCard>
      </div>

      <Row gutter={16}>
        <Col span={24}>
          <ChartCard title="所属模块统计 · 分布">
            <EChart height={320} loading={loading} option={horizontalBarOption(data?.modules ?? [], '#12b76a')} />
          </ChartCard>
        </Col>
      </Row>
    </div>
  );
};

export default InspectStats;

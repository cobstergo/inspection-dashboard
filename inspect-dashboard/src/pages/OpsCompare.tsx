import React, { useEffect, useState } from 'react';
import { Alert, Card, Table, Tag, Typography } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import KPICard from '../components/KPICard';
import { fetchOpsComparison } from '../api/inspect';
import type { OpsComparison, OpsMetric } from '../api/inspect';

const PALETTE = ['#3b82f6', '#12b76a', '#f79009', '#7c3aed', '#0ea5e9', '#f04438', '#34d399'];

/** 按单位格式化数值 */
const formatValue = (value: number, unit: string) => {
  if (unit === '%') return `${value.toFixed(1)}%`;
  if (unit === '次/人/周') return `${value.toFixed(1)} 次/人/周`;
  return value.toLocaleString();
};

/** 变化量：比率类用 pt（百分点），计数类用千分位 */
const formatChange = (value: number, unit: string) => {
  const sign = value > 0 ? '+' : '';
  if (unit === '%') return `${sign}${value.toFixed(1)}pt`;
  return `${sign}${value.toLocaleString()}`;
};

const columns: ColumnsType<OpsMetric> = [
  { title: '指标', dataIndex: 'name', width: 130 },
  {
    title: '本期',
    dataIndex: 'current',
    align: 'right',
    width: 150,
    render: (v: number, row) => <strong>{formatValue(v, row.unit)}</strong>,
  },
  {
    title: '上期',
    dataIndex: 'previous',
    align: 'right',
    width: 150,
    render: (v: number, row) => <span style={{ color: '#8c8c8c' }}>{formatValue(v, row.unit)}</span>,
  },
  {
    title: '变化',
    dataIndex: 'change',
    align: 'right',
    width: 120,
    render: (v: number, row) => formatChange(v, row.unit),
  },
  {
    title: '环比',
    dataIndex: 'change_pct',
    align: 'right',
    width: 110,
    render: (v: number, row) => (
      <Tag color={row.is_up ? 'green' : 'red'}>
        {row.is_up ? '▲' : '▼'} {Math.abs(v)}%
      </Tag>
    ),
  },
  {
    title: '说明',
    dataIndex: 'note',
    render: (v: string) => <span style={{ color: '#8c8c8c' }}>{v}</span>,
  },
];

/**
 * 页签二「运营对比分析」：运营参数 KPI + 期间环比表。
 * 对应 docs/巡检统计运营看板设计文档.md 第 5 章，数据源为 op_report 表最近两个期间。
 */
const OpsCompare: React.FC = () => {
  const [data, setData] = useState<OpsComparison | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    fetchOpsComparison()
      .then((res) => { if (!cancelled) setData(res); })
      .catch((e: Error) => { if (!cancelled) setError(e.message); })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
  }, []);

  const metrics = data?.metrics ?? [];

  return (
    <div>
      <div style={{ marginBottom: 16 }}>
        <Typography.Text type="secondary">
          {data?.current_period
            ? `本期 ${data.current_period}${data.previous_period ? ` · 对比上期 ${data.previous_period}` : ''}`
            : '运营效果期间对比'}
        </Typography.Text>
      </div>

      {error && <Alert type="error" showIcon message="数据加载失败" description={error} style={{ marginBottom: 16 }} />}
      {!error && !loading && metrics.length === 0 && (
        <Alert type="info" showIcon message="暂无运营对比数据" description="op_report 表中还没有统计数据。" style={{ marginBottom: 16 }} />
      )}

      <div className="kpi-grid-4">
        {metrics.map((m, i) => (
          <KPICard
            key={m.key}
            title={m.name}
            value={m.unit === '%' || m.unit === '次/人/周' ? m.current.toFixed(1) : m.current.toLocaleString()}
            suffix={m.unit || undefined}
            change={{ value: m.change_pct, isUp: m.is_up }}
            color={PALETTE[i % PALETTE.length]}
            loading={loading}
          />
        ))}
      </div>

      <Card size="small" title="期间环比明细" style={{ borderRadius: 8 }}>
        <Table
          columns={columns}
          dataSource={metrics}
          rowKey="key"
          loading={loading}
          size="small"
          pagination={false}
        />
      </Card>
    </div>
  );
};

export default OpsCompare;

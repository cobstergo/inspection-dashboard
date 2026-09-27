import React, { useEffect, useState } from 'react';
import { Card, Kpi } from '../components/ui';
import { COLORS } from '../components/theme';
import { SkeletonOverlay } from '../components/feedback';
import { useToast } from '../components/toast';
import { fetchOpsComparison } from '../api/inspect';
import type { OpsComparison, OpsMetric } from '../api/inspect';

export interface OpsCompareProps {
  refreshKey: number;
}

/** 未知值统一显示为 “-”：后端对推不出来的指标返回 null，而不是 0 */
const DASH = '-';

/** 按单位格式化运营指标值；null 表示「未知」 */
const formatValue = (v: number | null, unit: string) => {
  if (v == null) return DASH;
  if (unit === '%') return `${v.toFixed(1)}%`;
  if (unit === '次/人/周') return `${v.toFixed(1)} 次/人/周`;
  return v.toLocaleString();
};

/** 变化量：比率类用 pt（百分点），计数类用千分位；未知显示 “-” */
const formatChange = (v: number | null, unit: string) => {
  if (v == null) return DASH;
  const sign = v > 0 ? '+' : '';
  return unit === '%' ? `${sign}${v.toFixed(1)}pt` : `${sign}${v.toLocaleString()}`;
};

/** KPI 主数值：比率类保留 1 位小数，计数类加千分位 */
const formatKpiNum = (v: number | null, unit: string) => {
  if (v == null) return DASH;
  return unit === '%' || unit === '次/人/周' ? v.toFixed(1) : v.toLocaleString();
};

/** 页签二「运营对比分析」：运营参数 KPI + 期间环比表（对应 demo 的 ops 视图） */
const OpsCompare: React.FC<OpsCompareProps> = ({ refreshKey }) => {
  const [data, setData] = useState<OpsComparison | null>(null);
  const [loading, setLoading] = useState(true);
  const toast = useToast();

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    fetchOpsComparison()
      .then((res) => {
        if (!cancelled) setData(res);
      })
      .catch((e: Error) => {
        if (!cancelled) toast(`加载失败：${e.message}`, false);
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [refreshKey, toast]);

  const metrics: OpsMetric[] = data?.metrics ?? [];

  return (
    <>
      <SkeletonOverlay show={loading && !data} />

      <div className="kpis">
        {metrics.map((m, i) => (
          <Kpi
            key={m.key}
            label={m.name}
            num={formatKpiNum(m.current, m.unit)}
            unit={m.current == null ? undefined : m.unit || undefined}
            delta={
              m.change_pct == null
                ? undefined
                : {
                    text: `${Math.abs(m.change_pct)}%`,
                    up: m.is_up === true,
                    mut: '环比',
                  }
            }
            color={COLORS[i % COLORS.length]}
          />
        ))}
      </div>

      <div className="grid">
        <Card
          span={12}
          title="运营对比分析 · 期间环比"
          hint={
            data?.current_period
              ? `本期（${data.current_period}）对比上期（${data.previous_period ?? '-'}）`
              : '运营效果期间对比'
          }
        >
          <div className="tbl-wrap" style={{ maxHeight: 'none' }}>
            <table className="cmp">
              <thead>
                <tr>
                  <th>指标</th>
                  <th>本期</th>
                  <th>上期</th>
                  <th>变化</th>
                  <th>环比</th>
                  <th>说明</th>
                </tr>
              </thead>
              <tbody>
                {metrics.length === 0 ? (
                  <tr>
                    <td colSpan={6}>
                      <div className="empty">
                        <div className="big">▤</div>暂无运营对比数据
                      </div>
                    </td>
                  </tr>
                ) : (
                  metrics.map((m) => (
                    <tr key={m.key}>
                      <td>{m.name}</td>
                      <td className="num">{formatValue(m.current, m.unit)}</td>
                      <td className="num" style={{ color: 'var(--muted)' }}>
                        {formatValue(m.previous, m.unit)}
                      </td>
                      <td className="num">{formatChange(m.change, m.unit)}</td>
                      <td
                        className="num"
                        style={{
                          color:
                            m.is_up == null
                              ? 'var(--muted)'
                              : m.is_up
                                ? 'var(--ok)'
                                : 'var(--danger)',
                        }}
                      >
                        {m.change_pct == null
                          ? DASH
                          : `${m.is_up ? '▲' : '▼'} ${Math.abs(m.change_pct)}%`}
                      </td>
                      <td style={{ color: 'var(--muted)' }}>{m.note}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </Card>
      </div>
    </>
  );
};

export default OpsCompare;

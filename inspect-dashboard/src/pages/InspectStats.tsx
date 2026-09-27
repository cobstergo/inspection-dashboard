import React, { useEffect, useMemo, useState } from 'react';
import { Card, HBarList, Insights, Kpi, RankList } from '../components/ui';
import { DailyChart, Donut, QuarterChart } from '../components/charts';
import { COLORS } from '../components/theme';
import { SkeletonOverlay } from '../components/feedback';
import { useToast } from '../components/toast';
import {
  fetchOverview,
  fetchTopSubmitters,
  PRODUCT_TYPES,
  SUBMITTER_DIMS,
  SUBMITTER_DIM_LABELS,
} from '../api/inspect';
import type { InspectOverview, TopSubmitters } from '../api/inspect';

export interface InspectStatsProps {
  range: number;
  /** 全局产品类型筛选，空字符串表示全部 */
  productType: string;
  refreshKey: number;
  /** 点击排行/环形图下钻：切换全局产品类型筛选 */
  onDrill: (productType: string) => void;
}

/** KPI 卡片取色：直接复用看板调色板的前五色，避免两处颜色各自演化 */
const KPI_COLORS = COLORS.slice(0, 5);

/** 页签一「巡检项统计」：KPI + 洞察摘要 + 8 张图表（对应 demo 的 stats 视图） */
const InspectStats: React.FC<InspectStatsProps> = ({ range, productType, refreshKey, onDrill }) => {
  const [data, setData] = useState<InspectOverview | null>(null);
  const [loading, setLoading] = useState(true);
  const [dailyType, setDailyType] = useState<'area' | 'bar'>('area');
  const [subDim, setSubDim] = useState<'week' | 'month' | 'quarter'>('week');
  const [submitters, setSubmitters] = useState<TopSubmitters | null>(null);
  const toast = useToast();

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    fetchOverview(range, productType || undefined)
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
  }, [range, productType, refreshKey, toast]);

  // 提交人排行独立取数：受「产品类型」筛选与「周/月/季」维度共同影响
  useEffect(() => {
    let cancelled = false;
    fetchTopSubmitters(subDim, productType || undefined)
      .then((res) => {
        if (!cancelled) setSubmitters(res);
      })
      .catch((e: Error) => {
        if (!cancelled) toast(`提交人排行加载失败：${e.message}`, false);
      });
    return () => {
      cancelled = true;
    };
  }, [subDim, productType, refreshKey, toast]);

  /** 由每日序列派生：本期累计、环比、最活跃日、TOP 领域与模块 */
  const derived = useMemo(() => {
    if (!data) return null;
    const current = data.daily.current;
    const curSum = current.reduce((s, d) => s + d.count, 0);
    const prevSum = data.daily.previous.reduce((s, d) => s + d.count, 0) || 1;
    const growth = Math.round(((curSum - prevSum) / prevSum) * 100);
    const busy = current.length
      ? current.reduce((a, b) => (b.count > a.count ? b : a), current[0])
      : null;
    const byValue = [...data.product_types].sort((a, b) => b.value - a.value);
    const mods = [...data.modules].sort((a, b) => b.value - a.value);
    return { curSum, growth, busy, topType: byValue[0], topMod: mods[0] };
  }, [data]);

  const kpi = data?.kpi;
  const daily = data?.daily ?? { range_days: range, current: [], previous: [] };

  return (
    <>
      <SkeletonOverlay show={loading && !data} />

      <div className="kpis">
        <Kpi
          label="当前库上总巡检项数量"
          num={kpi?.total_items ?? 0}
          unit="项"
          delta={
            derived
              ? {
                  text: `${Math.abs(derived.growth)}%`,
                  up: derived.growth >= 0,
                  mut: '更新量环比',
                }
              : undefined
          }
          color={KPI_COLORS[0]}
        />
        <Kpi
          label="活跃巡检项数目"
          num={kpi?.active_items ?? 0}
          unit="项"
          note={kpi ? `活跃占比 ${kpi.active_rate}%` : undefined}
          color={KPI_COLORS[1]}
        />
        <Kpi
          label="涉及产品领域"
          num={kpi?.product_type_count ?? 0}
          unit="类"
          color={KPI_COLORS[2]}
        />
        <Kpi label="涉及部门" num={kpi?.department_count ?? 0} unit="个" color={KPI_COLORS[3]} />
        <Kpi
          label="巡检项代码量"
          num={kpi ? (kpi.total_code_lines / 10000).toFixed(1) : '0.0'}
          unit="万行"
          note={kpi ? `均 ${kpi.avg_code_lines.toLocaleString()} 行/项` : undefined}
          color={KPI_COLORS[4]}
        />
      </div>

      {derived && kpi && (
        <Insights
          text={
            <>
              近{range}天累计更新 <b>{derived.curSum}</b> 项，较上期
              <b>
                {derived.growth >= 0
                  ? `增长 ${derived.growth}%`
                  : `下降 ${Math.abs(derived.growth)}%`}
              </b>
              ；<b>{derived.topType?.name ?? '-'}</b> 类巡检项最多（{derived.topType?.value ?? 0}{' '}
              项）； 最活跃日为 <b>{derived.busy?.label ?? '-'}</b>（{derived.busy?.count ?? 0}{' '}
              项）。
            </>
          }
          chips={[
            { value: kpi.total_items, label: '巡检项总数' },
            { value: `${kpi.active_rate}%`, label: '活跃率' },
            { value: `${derived.growth >= 0 ? '+' : ''}${derived.growth}%`, label: '环比增长' },
            { value: derived.topMod?.name ?? '-', label: '模块 TOP1' },
          ]}
        />
      )}

      <div className="grid">
        <Card span={4} title="产品领域排行" hint="按巡检项数量 · 含占比（点击下钻）">
          <RankList data={data?.product_types ?? []} order={PRODUCT_TYPES} onDrill={onDrill} />
        </Card>

        <Card
          span={8}
          title="每日巡检项更新数量"
          headExtra={
            <div className="mini-toggle">
              <button
                className={dailyType === 'area' ? 'active' : ''}
                onClick={() => setDailyType('area')}
              >
                面积
              </button>
              <button
                className={dailyType === 'bar' ? 'active' : ''}
                onClick={() => setDailyType('bar')}
              >
                柱状
              </button>
            </div>
          }
        >
          <div className="chart-legend">
            <span className="l">
              <span className="sw" />
              本期
            </span>
            <span className="l">
              <span className="sw dash" />
              上期
            </span>
          </div>
          <DailyChart current={daily.current} previous={daily.previous} type={dailyType} />
        </Card>

        <Card span={4} title="产品领域构成" hint="按产品类型（点击下钻）">
          <Donut data={data?.product_types ?? []} order={PRODUCT_TYPES} onDrill={onDrill} />
        </Card>

        <Card span={8} title="所属模块分布" hint="依据巡检项基本信息 · 所属模块">
          <HBarList data={data?.modules ?? []} />
        </Card>

        <Card span={4} title="各部门巡检项数量" hint="按最近提交人所属部门统计">
          <HBarList data={data?.departments ?? []} />
        </Card>

        <Card span={4} title="对应巡检项版本" hint="按版本区间分布">
          <HBarList data={data?.versions ?? []} />
        </Card>

        <Card
          span={4}
          title="提交人排行"
          hint={
            submitters
              ? `${SUBMITTER_DIM_LABELS[subDim]} ${submitters.start_date} ~ ${submitters.end_date} · ${productType || '全部产品类型'}`
              : undefined
          }
          headExtra={
            <div className="mini-toggle">
              {SUBMITTER_DIMS.map((d) => (
                <button
                  key={d.value}
                  className={subDim === d.value ? 'active' : ''}
                  onClick={() => setSubDim(d.value)}
                >
                  {d.label}
                </button>
              ))}
            </div>
          }
        >
          <RankList
            data={(submitters?.submitters ?? []).map((s) => ({
              name: s.emp_name || s.emp_no,
              value: s.count,
              tip: `${s.emp_name || s.emp_no}（${s.emp_no}）· ${s.dept_name || '-'} · 提交 ${s.count} 次`,
            }))}
          />
        </Card>

        <Card span={12} title="季度巡检项统计" hint="季度新增 / 活跃趋势（近两年）">
          <QuarterChart data={data?.quarters ?? []} />
        </Card>
      </div>
    </>
  );
};

export default InspectStats;

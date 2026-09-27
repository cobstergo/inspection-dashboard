import React from 'react';
import type { DailyPoint, NameValue, QuarterPoint } from '../api/inspect';

/** demo 的调色板 */
export const COLORS = [
  '#2f6bff',
  '#12b76a',
  '#f79009',
  '#7c3aed',
  '#0ea5e9',
  '#f04438',
  '#34d399',
  '#a78bfa',
  '#38bdf8',
  '#fb7185',
];

/* ==================== 环形图 ==================== */

export interface DonutProps {
  /** 名称 + 数量二元组 */
  data: NameValue[];
  /** 固定展示顺序（如产品类型），同时决定扇区配色顺序 */
  order?: string[];
  /** 点击扇区或图例项时回调，通常用于下钻筛选 */
  onDrill?: (name: string) => void;
}

/**
 * 产品领域构成环形图（demo 的 .donut-wrap）。
 *
 * 每段扇区用 stroke-dasharray / stroke-dashoffset 沿圆周排布，圆心显示总数，
 * 右侧图例给出数量与占比。
 *
 * @param data    名称 + 数量二元组
 * @param order   固定展示顺序；不传则沿用调用方给出的顺序
 * @param onDrill 扇区 / 图例点击回调
 */
export const Donut: React.FC<DonutProps> = ({ data, order, onDrill }) => {
  const stats = order
    ? [...data].sort((a, b) => order.indexOf(a.name) - order.indexOf(b.name))
    : [...data];
  const total = stats.reduce((s, d) => s + d.value, 0);
  const R = 66;
  const C = 2 * Math.PI * R;
  let offset = 0;

  const segments = stats.map((d, i) => {
    const len = total ? (d.value / total) * C : 0;
    const node = (
      <circle
        key={d.name}
        className="seg"
        cx={85}
        cy={85}
        r={R}
        fill="none"
        stroke={COLORS[i % COLORS.length]}
        strokeWidth={24}
        strokeDasharray={`${len.toFixed(2)} ${(C - len).toFixed(2)}`}
        strokeDashoffset={(-offset).toFixed(2)}
        transform="rotate(-90 85 85)"
        data-tip={`${d.name}：${d.value} 项 (${total ? ((d.value / total) * 100).toFixed(1) : 0}%)`}
        onClick={() => onDrill?.(d.name)}
      />
    );
    offset += len;
    return node;
  });

  return (
    <div className="donut-wrap">
      <div className="donut-holder">
        <svg
          className="chart"
          width={170}
          height={170}
          viewBox="0 0 170 170"
          role="img"
          aria-label="产品领域构成"
        >
          <circle cx={85} cy={85} r={R} fill="none" stroke="var(--line-2)" strokeWidth={24} />
          {segments}
        </svg>
        <div className="donut-center">
          <b>{total}</b>
          <span>巡检项</span>
        </div>
      </div>
      <ul className="legend">
        {stats.map((d, i) => (
          <li key={d.name} onClick={() => onDrill?.(d.name)}>
            <span className="dot" style={{ background: COLORS[i % COLORS.length] }} />
            {d.name}
            <b>{d.value}</b>
            <span className="pc">{total ? ((d.value / total) * 100).toFixed(1) : 0}%</span>
          </li>
        ))}
      </ul>
    </div>
  );
};

/* ==================== 每日更新（本期 + 上期对比） ==================== */

export interface DailyChartProps {
  /** 本期每日数据 */
  current: DailyPoint[];
  /** 等长的上期每日数据，以虚线叠加对比 */
  previous: DailyPoint[];
  /** 本期呈现形态：面积图或柱状图 */
  type: 'area' | 'bar';
}

/**
 * 每日巡检项更新数量（demo 的 #dailyChart）。
 *
 * 纵轴上限取本期与上期的最大值再上浮 15%；本期按 `type` 渲染为面积或柱状，
 * 上期固定为虚线折线；面积模式下额外绘制数据点以便悬停提示。
 *
 * @param current  本期每日数据
 * @param previous 等长的上期每日数据
 * @param type     本期呈现形态
 */
export const DailyChart: React.FC<DailyChartProps> = ({ current, previous, type }) => {
  const W = 600;
  const H = 210;
  const L = 34;
  const R = 14;
  const T = 16;
  const B = 26;

  const all = [...current, ...previous];
  const rawMax = all.length ? Math.max(...all.map((d) => d.count)) : 0;
  const maxV = rawMax * 1.15 || 1;
  const n = current.length;
  const pw = n > 1 ? (W - L - R) / (n - 1) : 0;
  const x = (i: number) => L + i * pw;
  const y = (v: number) => T + (H - T - B) * (1 - v / maxV);

  const grid: React.ReactNode[] = [];
  for (let g = 0; g <= 3; g++) {
    const v = (maxV * g) / 3;
    const yy = y(v);
    grid.push(<line key={`g${g}`} className="gridline" x1={L} y1={yy} x2={W - R} y2={yy} />);
    grid.push(
      <text key={`t${g}`} className="axis-t" x={L - 6} y={yy + 4} textAnchor="end">
        {Math.round(v)}
      </text>
    );
  }

  let main: React.ReactNode = null;
  if (type === 'bar') {
    const bw = Math.max(3, Math.min(20, pw * 0.55));
    main = current.map((d, i) => (
      <rect
        key={d.date}
        className="bar"
        x={x(i) - bw / 2}
        y={y(d.count)}
        width={bw}
        height={H - B - y(d.count)}
        rx={2}
        data-tip={`${d.label} 更新 ${d.count} 项`}
      />
    ));
  } else {
    const pts = current.map((d, i) => `${x(i)},${y(d.count)}`).join(' ');
    main = (
      <>
        <polygon className="area" points={`${pts} ${W - R},${H - B} ${L},${H - B}`} />
        <polyline className="line" points={pts} />
      </>
    );
  }

  const prevPts = previous.map((d, i) => `${x(i)},${y(d.count)}`).join(' ');
  const step = Math.max(1, Math.floor(n / 7));

  return (
    <svg className="chart" viewBox={`0 0 ${W} ${H}`} role="img" aria-label="每日巡检项更新数量">
      <defs>
        <linearGradient id="gArea" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#2f6bff" stopOpacity=".25" />
          <stop offset="100%" stopColor="#2f6bff" stopOpacity="0" />
        </linearGradient>
      </defs>
      {grid}
      {main}
      {previous.length > 1 && <polyline className="line prev" points={prevPts} />}
      {type !== 'bar' &&
        current.map((d, i) => (
          <circle
            key={`d${d.date}`}
            className="dot"
            cx={x(i)}
            cy={y(d.count)}
            r={3}
            data-tip={`${d.label} 更新 ${d.count} 项`}
          />
        ))}
      {current.map((d, i) =>
        i % step === 0 ? (
          <text key={`x${d.date}`} className="axis-t" x={x(i)} y={H - 8} textAnchor="middle">
            {d.label}
          </text>
        ) : null
      )}
    </svg>
  );
};

/* ==================== 季度统计（柱 + 折线） ==================== */

export interface QuarterChartProps {
  /** 季度序列，按时间升序 */
  data: QuarterPoint[];
}

/**
 * 季度巡检项统计（demo 的 #quarterChart）。
 *
 * 柱状为该季度新增数，折线为该季度有更新的巡检项数；数据为空时渲染空态。
 *
 * @param data 季度序列，按时间升序
 */
export const QuarterChart: React.FC<QuarterChartProps> = ({ data }) => {
  const W = 1080;
  const H = 230;
  const L = 40;
  const R = 16;
  const T = 16;
  const B = 28;

  if (!data.length) {
    return (
      <div className="empty">
        <div className="big">▤</div>暂无季度数据
      </div>
    );
  }

  const rawMax = Math.max(...data.map((d) => Math.max(d.added, d.active_count)));
  const maxV = rawMax * 1.15 || 1;
  const pw = (W - L - R) / data.length;
  const bw = Math.min(26, pw * 0.5);
  const x = (i: number) => L + i * pw + pw / 2;
  const y = (v: number) => T + (H - T - B) * (1 - v / maxV);

  const grid: React.ReactNode[] = [];
  for (let g = 0; g <= 3; g++) {
    const v = (maxV * g) / 3;
    const yy = y(v);
    grid.push(<line key={`g${g}`} className="gridline" x1={L} y1={yy} x2={W - R} y2={yy} />);
    grid.push(
      <text key={`t${g}`} className="axis-t" x={L - 6} y={yy + 4} textAnchor="end">
        {Math.round(v)}
      </text>
    );
  }

  const activePts = data.map((d, i) => `${x(i)},${y(d.active_count)}`).join(' ');

  return (
    <svg className="chart" viewBox={`0 0 ${W} ${H}`} role="img" aria-label="季度巡检项统计">
      {grid}
      {data.map((d, i) => (
        <rect
          key={`b${d.quarter}`}
          className="bar"
          x={x(i) - bw / 2}
          y={y(d.added)}
          width={bw}
          height={H - B - y(d.added)}
          rx={4}
          data-tip={`${d.quarter} 新增 ${d.added} 项`}
        />
      ))}
      <polyline className="line" points={activePts} />
      {data.map((d, i) => (
        <circle
          key={`d${d.quarter}`}
          className="dot"
          cx={x(i)}
          cy={y(d.active_count)}
          r={3.5}
          data-tip={`${d.quarter} 活跃 ${d.active_count} 项`}
        />
      ))}
      {data.map((d, i) => (
        <text key={`x${d.quarter}`} className="axis-t" x={x(i)} y={H - 8} textAnchor="middle">
          {d.quarter}
        </text>
      ))}
    </svg>
  );
};

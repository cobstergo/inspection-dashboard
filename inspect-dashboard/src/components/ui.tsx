import React, { useEffect, useState } from 'react';
import type { NameValue } from '../api/inspect';

/* ==================== 卡片 ==================== */

export interface CardProps {
  /** 12 栅格占位，默认整行 */
  span?: 3 | 4 | 5 | 6 | 7 | 8 | 12;
  title?: string;
  hint?: string;
  /** 标题行右侧附加内容（如「面积/柱状」切换） */
  headExtra?: React.ReactNode;
  children?: React.ReactNode;
}

/** demo 的 .card：标题左侧竖条 + 灰色 hint。 */
export const Card: React.FC<CardProps> = ({ span = 12, title, hint, headExtra, children }) => (
  <div className={`card span${span}`}>
    {title && (headExtra
      ? <div className="chart-head"><h3><i className="mk" />{title}</h3>{headExtra}</div>
      : <h3><i className="mk" />{title}</h3>)}
    {hint && <div className="hint">{hint}</div>}
    {children}
  </div>
);

/* ==================== 迷你走势线 ==================== */

const Spark: React.FC<{ vals: number[]; color: string }> = ({ vals, color }) => {
  const w = 76;
  const h = 30;
  if (vals.length < 2) return <svg className="spark" viewBox={`0 0 ${w} ${h}`} />;
  const max = Math.max(...vals);
  const min = Math.min(...vals);
  const rng = (max - min) || 1;
  const pts = vals
    .map((v, i) => `${((i / (vals.length - 1)) * w).toFixed(1)},${(h - ((v - min) / rng) * (h - 6) - 3).toFixed(1)}`)
    .join(' ');
  return (
    <svg className="spark" viewBox={`0 0 ${w} ${h}`} aria-hidden="true">
      <polyline points={pts} fill="none" stroke={color} strokeWidth={2} strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
};

/* ==================== KPI 卡 ==================== */

export interface KpiProps {
  label: string;
  num: React.ReactNode;
  unit?: string;
  /** 环比：text 为显示文案，up 决定颜色与箭头 */
  delta?: { text: string; up: boolean; mut?: string };
  /** 无箭头的备注文案（如「活跃占比 80.0%」），与 delta 二选一 */
  note?: React.ReactNode;
  color: string;
  /** 走势线数据，不传则不渲染 */
  spark?: number[];
}

export const Kpi: React.FC<KpiProps> = ({ label, num, unit, delta, note, color, spark }) => (
  <div className="kpi">
    <div className="kpi-top">
      <span className="label">{label}</span>
      <span className="dot" style={{ background: color }} />
    </div>
    <div className="num">
      {num}
      {unit && <small>{unit}</small>}
    </div>
    <div className="kpi-bottom">
      {delta
        ? (
          <span className={`delta ${delta.up ? 'up' : 'down'}`}>
            {delta.up ? '▲' : '▼'} {delta.text}
            {delta.mut && <span className="mut">{delta.mut}</span>}
          </span>
        )
        : note
          ? <span className="delta"><span className="mut">{note}</span></span>
          : <span />}
      {spark && spark.length > 1 && <Spark vals={spark} color={color} />}
    </div>
  </div>
);

/* ==================== 洞察摘要 ==================== */

export interface InsightsProps {
  text: React.ReactNode;
  chips: { value: React.ReactNode; label: string }[];
}

export const Insights: React.FC<InsightsProps> = ({ text, chips }) => (
  <div className="insights">
    <div className="insights-main">
      <div className="insights-ico">◆</div>
      <div>
        <div className="insights-title">洞察摘要</div>
        <div className="insights-text">{text}</div>
      </div>
    </div>
    <div className="insights-chips">
      {chips.map((c) => (
        <div className="ichip" key={c.label}>
          <b>{c.value}</b>
          <span>{c.label}</span>
        </div>
      ))}
    </div>
  </div>
);

/* ==================== 横向条形分布 ==================== */

const BAR_CLASSES = ['', 'a', 'b', 'c', 'd'];

export interface HBarListProps {
  data: NameValue[];
  onDrill?: (name: string) => void;
}

/** demo 的 .hbar-row 列表；挂载后再设置宽度以触发 CSS 过渡动画。 */
export const HBarList: React.FC<HBarListProps> = ({ data, onDrill }) => {
  const [ready, setReady] = useState(false);
  useEffect(() => {
    setReady(false);
    const id = window.setTimeout(() => setReady(true), 30);
    return () => window.clearTimeout(id);
  }, [data]);

  if (!data.length) {
    return <div className="empty"><div className="big">▤</div>暂无数据</div>;
  }

  const max = Math.max(...data.map((d) => d.value)) || 1;
  const total = data.reduce((s, d) => s + d.value, 0) || 1;

  return (
    <>
      {data.map((d, i) => (
        <div className="hbar-row" key={d.name} onClick={() => onDrill?.(d.name)}>
          <div className="name">{d.name}</div>
          <div className="hbar-track">
            <div
              className={`hbar-fill ${BAR_CLASSES[i % BAR_CLASSES.length]}`}
              style={{ width: ready ? `${(d.value / max * 100).toFixed(1)}%` : '0%' }}
            />
          </div>
          <div className="val">{d.value}</div>
          <div className="pct">{(d.value / total * 100).toFixed(1)}%</div>
        </div>
      ))}
    </>
  );
};

/* ==================== 产品领域排行 ==================== */

export interface RankListProps {
  data: NameValue[];
  /** 产品类型的固定展示顺序 */
  order?: string[];
  onDrill?: (name: string) => void;
}

export const RankList: React.FC<RankListProps> = ({ data, order, onDrill }) => {
  if (!data.length) {
    return <div className="empty"><div className="big">▤</div>暂无数据</div>;
  }
  const sorted = order
    ? [...data].sort((a, b) => order.indexOf(a.name) - order.indexOf(b.name))
    : [...data];
  const max = Math.max(...sorted.map((d) => d.value)) || 1;
  const total = sorted.reduce((s, d) => s + d.value, 0) || 1;

  return (
    <>
      {sorted.map((d, i) => (
        <div className="rank-item" key={d.name} onClick={() => onDrill?.(d.name)}>
          <span className="rank-idx">{i + 1}</span>
          <span className="rank-name">{d.name}</span>
          <div className="rank-track">
            <div className="rank-fill" style={{ width: `${(d.value / max * 100).toFixed(1)}%` }} />
          </div>
          <span className="rank-val">{d.value}</span>
          <span className="rank-delta" style={{ color: 'var(--muted)' }}>
            {(d.value / total * 100).toFixed(1)}%
          </span>
        </div>
      ))}
    </>
  );
};

/* ==================== 胶囊筛选 ==================== */

export interface ChipsProps {
  options: string[];
  value: string;
  onChange: (value: string) => void;
  /** 空值对应的「全部」文案 */
  allLabel?: string;
}

export const Chips: React.FC<ChipsProps> = ({ options, value, onChange, allLabel = '全部' }) => (
  <div className="chips">
    <button className={`chip ${value === '' ? 'active' : ''}`} onClick={() => onChange('')}>{allLabel}</button>
    {options.map((o) => (
      <button key={o} className={`chip ${value === o ? 'active' : ''}`} onClick={() => onChange(o)}>{o}</button>
    ))}
  </div>
);

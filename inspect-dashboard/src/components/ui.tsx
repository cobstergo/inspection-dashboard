import React, { useEffect, useState } from 'react';
import type { NameValue } from '../api/inspect';

/* ==================== 卡片 ==================== */

export interface CardProps {
  /** 12 栅格占位，默认整行 */
  span?: 3 | 4 | 5 | 6 | 7 | 8 | 12;
  /** 卡片标题；不传则不渲染标题行 */
  title?: string;
  /** 标题下方的灰色说明文案 */
  hint?: string;
  /** 标题行右侧附加内容（如「面积/柱状」切换）；传入后标题行改用 .chart-head 布局 */
  headExtra?: React.ReactNode;
  /** 卡片主体 */
  children?: React.ReactNode;
}

/**
 * 内容卡片（demo 的 .card）。
 *
 * 标题左侧带主题色竖条；传入 headExtra 时标题与附加内容分居两端。
 *
 * @param span      12 栅格中占用的列数，默认整行
 * @param title     卡片标题
 * @param hint      标题下方的灰色说明
 * @param headExtra 标题行右侧内容
 * @param children  卡片主体
 */
export const Card: React.FC<CardProps> = ({ span = 12, title, hint, headExtra, children }) => (
  <div className={`card span${span}`}>
    {title &&
      (headExtra ? (
        <div className="chart-head">
          <h3>
            <i className="mk" />
            {title}
          </h3>
          {headExtra}
        </div>
      ) : (
        <h3>
          <i className="mk" />
          {title}
        </h3>
      ))}
    {hint && <div className="hint">{hint}</div>}
    {children}
  </div>
);

/* ==================== 迷你走势线 ==================== */

/**
 * KPI 卡右下角的迷你走势线。
 *
 * 点数少于 2 时返回空 SVG 占位，以保持卡片底部高度一致。
 *
 * @param vals  走势数值序列，按时间先后排列
 * @param color 折线颜色，通常取该 KPI 的主题色
 */
const Spark: React.FC<{ vals: number[]; color: string }> = ({ vals, color }) => {
  const w = 76;
  const h = 30;
  if (vals.length < 2) return <svg className="spark" viewBox={`0 0 ${w} ${h}`} />;
  const max = Math.max(...vals);
  const min = Math.min(...vals);
  const rng = max - min || 1;
  const pts = vals
    .map(
      (v, i) =>
        `${((i / (vals.length - 1)) * w).toFixed(1)},${(h - ((v - min) / rng) * (h - 6) - 3).toFixed(1)}`
    )
    .join(' ');
  return (
    <svg className="spark" viewBox={`0 0 ${w} ${h}`} aria-hidden="true">
      <polyline
        points={pts}
        fill="none"
        stroke={color}
        strokeWidth={2}
        strokeLinecap="round"
        strokeLinejoin="round"
      />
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

/**
 * KPI 指标卡（demo 的 .kpi）。
 *
 * 底部区域三选一：`delta`（带涨跌箭头的环比）优先，其次 `note`（无箭头备注），
 * 都没有则留空。
 *
 * @param label 指标名称
 * @param num   主数值，调用方需自行完成格式化
 * @param unit  单位，以 <small> 形式紧跟主数值
 * @param delta 环比信息，`up` 决定箭头方向与配色
 * @param note  无箭头的备注文案，与 delta 二选一
 * @param color 右上角色点颜色
 * @param spark 走势线数据，不传则不渲染
 */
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
      {delta ? (
        <span className={`delta ${delta.up ? 'up' : 'down'}`}>
          {delta.up ? '▲' : '▼'} {delta.text}
          {delta.mut && <span className="mut">{delta.mut}</span>}
        </span>
      ) : note ? (
        <span className="delta">
          <span className="mut">{note}</span>
        </span>
      ) : (
        <span />
      )}
      {spark && spark.length > 1 && <Spark vals={spark} color={color} />}
    </div>
  </div>
);

/* ==================== 洞察摘要 ==================== */

export interface InsightsProps {
  /** 叙事文案，内部可含 <b> 高亮 */
  text: React.ReactNode;
  /** 右侧关键指标 chips */
  chips: { value: React.ReactNode; label: string }[];
}

/**
 * 洞察摘要条（demo 的 .insights）：左侧自动叙事，右侧关键指标。
 *
 * @param text  由页面依据统计数据拼装的叙事文案
 * @param chips 关键指标，按传入顺序渲染
 */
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
  /** 名称 + 数量二元组，调用方已按数量降序排好 */
  data: NameValue[];
  /** 点击某一行时回调，通常用于把该维度作为筛选条件下钻 */
  onDrill?: (name: string) => void;
}

/**
 * 横向条形分布（demo 的 .hbar-row）。
 *
 * 条宽相对本组最大值归一化，右侧同时给出数量与占本组总数的百分比。
 * 宽度在挂载后延迟 30ms 再设置，用于触发 CSS 的 width 过渡动画。
 *
 * @param data    名称 + 数量二元组
 * @param onDrill 行点击回调
 */
export const HBarList: React.FC<HBarListProps> = ({ data, onDrill }) => {
  const [ready, setReady] = useState(false);
  useEffect(() => {
    setReady(false);
    const id = window.setTimeout(() => setReady(true), 30);
    return () => window.clearTimeout(id);
  }, [data]);

  if (!data.length) {
    return (
      <div className="empty">
        <div className="big">▤</div>暂无数据
      </div>
    );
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
              style={{ width: ready ? `${((d.value / max) * 100).toFixed(1)}%` : '0%' }}
            />
          </div>
          <div className="val">{d.value}</div>
          <div className="pct">{((d.value / total) * 100).toFixed(1)}%</div>
        </div>
      ))}
    </>
  );
};

/* ==================== 产品领域排行 ==================== */

/** 排行项：在「名称 + 数量」基础上可携带悬停提示 */
export interface RankItem extends NameValue {
  /** 悬停提示文本，配合全局 TooltipHost 的 data-tip 属性生效 */
  tip?: string;
}

export interface RankListProps {
  /** 排行数据 */
  data: RankItem[];
  /** 固定展示顺序（如产品类型）；未出现在该数组中的项排在最后 */
  order?: string[];
  /** 点击某一行时回调，通常用于下钻筛选 */
  onDrill?: (name: string) => void;
}

/**
 * 产品领域排行（demo 的 .rank-item）。
 *
 * 前三名序号底色依次为主题蓝、浅蓝、青色；条宽相对最大值归一化，
 * 末列展示该行占本组总数的百分比。
 *
 * @param data    名称 + 数量二元组
 * @param order   固定展示顺序；不传则沿用调用方给出的顺序
 * @param onDrill 行点击回调
 */
export const RankList: React.FC<RankListProps> = ({ data, order, onDrill }) => {
  if (!data.length) {
    return (
      <div className="empty">
        <div className="big">▤</div>暂无数据
      </div>
    );
  }
  const sorted = order
    ? [...data].sort((a, b) => order.indexOf(a.name) - order.indexOf(b.name))
    : [...data];
  const max = Math.max(...sorted.map((d) => d.value)) || 1;
  const total = sorted.reduce((s, d) => s + d.value, 0) || 1;

  return (
    <>
      {sorted.map((d, i) => (
        <div className="rank-item" key={d.name} data-tip={d.tip} onClick={() => onDrill?.(d.name)}>
          <span className="rank-idx">{i + 1}</span>
          <span className="rank-name">{d.name}</span>
          <div className="rank-track">
            <div
              className="rank-fill"
              style={{ width: `${((d.value / max) * 100).toFixed(1)}%` }}
            />
          </div>
          <span className="rank-val">{d.value}</span>
          <span className="rank-delta" style={{ color: 'var(--muted)' }}>
            {((d.value / total) * 100).toFixed(1)}%
          </span>
        </div>
      ))}
    </>
  );
};

/* ==================== 胶囊筛选 ==================== */

export interface ChipsProps {
  /** 可选值列表，不含「全部」项 */
  options: string[];
  /** 当前值；空字符串表示「全部」 */
  value: string;
  /** 选中变化回调；点击「全部」时回传空字符串 */
  onChange: (value: string) => void;
  /** 「全部」项的文案 */
  allLabel?: string;
}

/**
 * 胶囊单选筛选（demo 的 .chip）。
 *
 * @param options  可选值
 * @param value    当前值，空字符串代表「全部」
 * @param onChange 值变化回调
 * @param allLabel 「全部」项文案
 */
export const Chips: React.FC<ChipsProps> = ({ options, value, onChange, allLabel = '全部' }) => (
  <div className="chips">
    <button className={`chip ${value === '' ? 'active' : ''}`} onClick={() => onChange('')}>
      {allLabel}
    </button>
    {options.map((o) => (
      <button key={o} className={`chip ${value === o ? 'active' : ''}`} onClick={() => onChange(o)}>
        {o}
      </button>
    ))}
  </div>
);

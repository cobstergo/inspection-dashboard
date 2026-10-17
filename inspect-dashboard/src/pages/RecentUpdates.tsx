import React, { useCallback, useEffect, useState } from 'react';
import { Card } from '../components/ui';
import DataTable from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { useToast } from '../components/toast';
import { fetchRecentItems } from '../api/inspect';
import type { InspectItem } from '../api/inspect';
import { downloadCsv } from '../utils/csv';
import { formatLocalDateTime, splitLocalDateTime } from '../utils/datetime';

export interface RecentUpdatesProps {
  /** 全局时间范围（天），与 demo 一致：最新更新列表跟随顶部时间范围 */
  range: number;
  keyword: string;
  onKeywordChange: (v: string) => void;
  refreshKey: number;
}

/** 一次展示全部命中项（demo 的该视图不分页） */
const PAGE_SIZE = 200;

/** 列定义对应 demo 的 RECENT_COLS：基本信息 + 提交人 + 提交人部门 + 提交时间 */
const columns: Column<InspectItem>[] = [
  { title: '检查项ID', render: (r) => <span className="mono">{r.item_id}</span> },
  { title: '所属模块', render: (r) => r.module_name || '-' },
  { title: '检查项名称(中文)', render: (r) => r.item_name_cn },
  { title: '版本范围', render: (r) => r.version_range || '-' },
  { title: '产品型号', render: (r) => r.product_model || '-' },
  {
    title: '产品类型',
    render: (r) => (r.product_type ? <span className="badge pt">{r.product_type}</span> : '-'),
  },
  {
    title: '代码行数',
    render: (r) =>
      r.code_lines === null || r.code_lines === undefined ? '-' : r.code_lines.toLocaleString(),
  },
  {
    title: '最新提交人',
    render: (r) => (
      <>
        <span className="sub">
          <span className="avatar">{(r.emp_name || '?').charAt(0)}</span>
          {r.emp_name || '-'}
        </span>
        {r.emp_no && (
          <span className="mono" style={{ color: 'var(--muted)', marginLeft: 6 }}>
            {r.emp_no}
          </span>
        )}
      </>
    ),
  },
  {
    title: '提交人部门',
    // 与页签三同一套展示：默认给一至三层路径，悬停显示完整一至六层
    render: (r) =>
      r.dept_path ? (
        <div className="dept" data-tip={r.dept_path_full || r.dept_path}>
          {r.dept_path}
        </div>
      ) : (
        '-'
      ),
  },
  {
    title: '提交时间',
    render: (r) => {
      if (!r.submit_time) return '-';
      // 后端存的是 UTC，直接展示会比本机时间少 8 小时，这里换算成本地时间
      const { date, time } = splitLocalDateTime(r.submit_time);
      return (
        <span className="mono">
          {date} <span style={{ color: 'var(--muted)' }}>{time}</span>
        </span>
      );
    },
  },
];

/** 导出 CSV 的表头，顺序与 columns 一致（工号单列在提交人之后） */
const CSV_HEADER = [
  '检查项ID',
  '所属模块',
  '检查项名称(中文)',
  '版本范围',
  '产品型号',
  '产品类型',
  '代码行数',
  '最新提交人',
  '提交人工号',
  '提交人部门',
  '提交时间',
];

/**
 * 把一行巡检项映射为 CSV 字段数组。
 *
 * @param r 巡检项明细
 * @returns 与 CSV_HEADER 一一对应的值数组
 */
const toCsvRow = (r: InspectItem) => [
  r.item_id,
  r.module_name,
  r.item_name_cn,
  r.version_range,
  r.product_model,
  r.product_type,
  r.code_lines,
  r.emp_name,
  r.emp_no,
  // 与表格同一口径：一至三层部门路径（页签三的 CSV 也用这个字段）
  r.dept_path,
  // 导出同样换算成本地时间，方便与现场记录逐条对时
  formatLocalDateTime(r.submit_time),
];

/**
 * 生成 yyyyMMdd 形式的文件名时间戳。
 *
 * @returns 形如 20260920 的字符串
 */
const stamp = () => {
  const d = new Date();
  const p = (n: number) => (n < 10 ? `0${n}` : `${n}`);
  return `${d.getFullYear()}${p(d.getMonth() + 1)}${p(d.getDate())}`;
};

/**
 * 以今天为基准偏移若干天，返回 yyyy-MM-dd。
 *
 * 用于把顶部选择的时间范围（近 N 天）换算成接口所需的起止日期。
 *
 * @param offsetDays 相对今天的天数偏移，负数表示过去
 * @returns 形如 2026-09-20 的日期字符串
 */
const dayString = (offsetDays: number) => {
  const d = new Date();
  d.setDate(d.getDate() + offsetDays);
  const p = (n: number) => (n < 10 ? `0${n}` : `${n}`);
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
};

/**
 * 页签四「最新更新的巡检项」：在基本信息基础上增加「提交人部门」与「提交时间」，
 * 按提交时间倒序（对应 demo 的 recent 视图）。
 */
const RecentUpdates: React.FC<RecentUpdatesProps> = ({
  range,
  keyword,
  onKeywordChange,
  refreshKey,
}) => {
  const [rows, setRows] = useState<InspectItem[]>([]);
  const [loading, setLoading] = useState(true);
  const toast = useToast();

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    fetchRecentItems({
      keyword: keyword || undefined,
      start_date: dayString(-(range - 1)),
      end_date: dayString(0),
      sort_by: 'submit_time',
      sort_dir: 'desc',
      page: 1,
      page_size: PAGE_SIZE,
    })
      .then((res) => {
        if (!cancelled) setRows(res.records);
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
  }, [range, keyword, refreshKey, toast]);

  const handleExport = useCallback(async () => {
    try {
      const res = await fetchRecentItems({
        keyword: keyword || undefined,
        start_date: dayString(-(range - 1)),
        end_date: dayString(0),
        sort_by: 'submit_time',
        sort_dir: 'desc',
        page: 1,
        page_size: PAGE_SIZE,
      });
      downloadCsv(`最新更新的巡检项_${stamp()}.csv`, CSV_HEADER, res.records.map(toCsvRow));
      toast(`已导出 ${res.records.length} 项`);
    } catch (e) {
      toast(`导出失败：${(e as Error).message}`, false);
    }
  }, [range, keyword, toast]);

  return (
    <div className="grid">
      <Card span={12}>
        <div className="toolbar">
          <input
            className="input"
            value={keyword}
            onChange={(e) => onKeywordChange(e.target.value)}
            placeholder="搜索 检查项ID / 名称 / 模块 / 提交人 / 工号 …"
          />
          <span className="count">共 {rows.length} 项</span>
          <button className="btn ghost" onClick={handleExport}>
            导出 CSV
          </button>
        </div>

        <DataTable
          columns={columns}
          rows={rows}
          rowKey={(r) => r.item_id}
          total={rows.length}
          page={1}
          pageSize={PAGE_SIZE}
          emptyText={loading ? '加载中…' : `近 ${range} 天内没有巡检项更新`}
          maxHeight={null}
          minWidth={1400}
        />
      </Card>
    </div>
  );
};

export default RecentUpdates;

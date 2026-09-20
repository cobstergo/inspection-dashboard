import React, { useCallback, useEffect, useState } from 'react';
import { Card } from '../components/ui';
import DataTable from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { useToast } from '../components/feedback';
import { fetchRecentItems } from '../api/inspect';
import type { InspectItem } from '../api/inspect';
import { downloadCsv } from '../utils/csv';

export interface RecentUpdatesProps {
  /** 全局时间范围（天），与 demo 一致：最新更新列表跟随顶部时间范围 */
  range: number;
  keyword: string;
  onKeywordChange: (v: string) => void;
  refreshKey: number;
}

/** demo 中该表一次展示全部命中项 */
const PAGE_SIZE = 200;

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
    render: (r) => (r.code_lines === null || r.code_lines === undefined ? '-' : r.code_lines.toLocaleString()),
  },
  {
    title: '最新提交人',
    render: (r) => (
      <>
        <span className="sub">
          <span className="avatar">{(r.emp_name || '?').charAt(0)}</span>
          {r.emp_name || '-'}
        </span>
        {r.emp_no && <span className="mono" style={{ color: 'var(--muted)', marginLeft: 6 }}>{r.emp_no}</span>}
      </>
    ),
  },
  {
    title: '提交时间',
    render: (r) => {
      if (!r.submit_time) return '-';
      const [date, time] = r.submit_time.split(' ');
      return (
        <span className="mono">
          {date} <span style={{ color: 'var(--muted)' }}>{time}</span>
        </span>
      );
    },
  },
];

const CSV_HEADER = ['检查项ID', '所属模块', '检查项名称(中文)', '版本范围', '产品型号',
  '产品类型', '代码行数', '最新提交人', '提交人工号', '提交时间'];

const toCsvRow = (r: InspectItem) => [
  r.item_id, r.module_name, r.item_name_cn, r.version_range, r.product_model,
  r.product_type, r.code_lines, r.emp_name, r.emp_no, r.submit_time,
];

const stamp = () => {
  const d = new Date();
  const p = (n: number) => (n < 10 ? `0${n}` : `${n}`);
  return `${d.getFullYear()}${p(d.getMonth() + 1)}${p(d.getDate())}`;
};

const dayString = (offsetDays: number) => {
  const d = new Date();
  d.setDate(d.getDate() + offsetDays);
  const p = (n: number) => (n < 10 ? `0${n}` : `${n}`);
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
};

/** 页签四「最新更新的巡检项」：在基本信息基础上增加提交时间，按提交时间倒序（对应 demo 的 recent 视图） */
const RecentUpdates: React.FC<RecentUpdatesProps> = ({ range, keyword, onKeywordChange, refreshKey }) => {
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
      .then((res) => { if (!cancelled) setRows(res.records); })
      .catch((e: Error) => { if (!cancelled) toast(`加载失败：${e.message}`, false); })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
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
          <button className="btn ghost" onClick={handleExport}>导出 CSV</button>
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

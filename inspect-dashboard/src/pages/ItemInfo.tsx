import React, { useCallback, useEffect, useState } from 'react';
import { Card, Chips } from '../components/ui';
import DataTable from '../components/DataTable';
import type { Column } from '../components/DataTable';
import { useToast } from '../components/feedback';
import { fetchItems, PRODUCT_TYPES } from '../api/inspect';
import type { InspectItem } from '../api/inspect';
import { downloadCsv } from '../utils/csv';

export interface ItemInfoProps {
  productType: string;
  onProductTypeChange: (v: string) => void;
  keyword: string;
  onKeywordChange: (v: string) => void;
  refreshKey: number;
}

/** 每页条数，与 demo 的 state.pageSize 保持一致 */
const PAGE_SIZE = 8;

/** 列定义对应 docs/巡检统计运营看板设计文档.md 6.2「表格字段」 */
const columns: Column<InspectItem>[] = [
  {
    sortKey: 'item_id',
    title: '检查项ID',
    render: (r) => <span className="mono">{r.item_id}</span>,
  },
  { sortKey: 'module_name', title: '所属模块', render: (r) => r.module_name || '-' },
  { sortKey: 'item_name_cn', title: '检查项名称(中文)', render: (r) => r.item_name_cn },
  { title: '检查项名称(英文)', render: (r) => r.item_name_en || '-' },
  { title: '检查分类', render: (r) => r.check_category || '-' },
  { title: '检查项分类', render: (r) => r.item_category || '-' },
  { title: '版本范围', render: (r) => r.version_range || '-' },
  { title: '产品型号', render: (r) => r.product_model || '-' },
  {
    title: '产品类型',
    render: (r) => (r.product_type ? <span className="badge pt">{r.product_type}</span> : '-'),
  },
  {
    title: 'OMRP链接',
    render: (r) =>
      r.omrp_link ? (
        <a className="omrp" href={r.omrp_link} target="_blank" rel="noopener noreferrer">
          查看
        </a>
      ) : (
        '-'
      ),
  },
  {
    sortKey: 'is_push',
    title: '推送/非推送',
    render: (r) =>
      r.is_push === 1 ? (
        <span className="badge on">推送</span>
      ) : (
        <span className="badge off">非推送</span>
      ),
  },
  {
    sortKey: 'onnet_cost_seconds',
    title: '现网耗时',
    render: (r) =>
      r.onnet_cost_seconds === null || r.onnet_cost_seconds === undefined
        ? '-'
        : `${r.onnet_cost_seconds.toFixed(1)} s`,
  },
  {
    sortKey: 'code_lines',
    title: '代码行数',
    render: (r) =>
      r.code_lines === null || r.code_lines === undefined ? '-' : r.code_lines.toLocaleString(),
  },
  {
    sortKey: 'emp_name',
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
    render: (r) =>
      r.dept_path ? (
        <div className="dept" data-tip={r.dept_path_full || r.dept_path}>
          {r.dept_path}
        </div>
      ) : (
        '-'
      ),
  },
];

/** 导出 CSV 的表头，顺序与 columns 一致 */
const CSV_HEADER = [
  '检查项ID',
  '所属模块',
  '检查项名称(中文)',
  '检查项名称(英文)',
  '检查分类',
  '检查项分类',
  '版本范围',
  '产品型号',
  '产品类型',
  'OMRP链接',
  '推送/非推送',
  '现网耗时(秒)',
  '代码行数',
  '最新提交人',
  '提交人工号',
  '提交人部门',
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
  r.item_name_en,
  r.check_category,
  r.item_category,
  r.version_range,
  r.product_model,
  r.product_type,
  r.omrp_link,
  r.is_push === 1 ? '推送' : '非推送',
  r.onnet_cost_seconds,
  r.code_lines,
  r.emp_name,
  r.emp_no,
  r.dept_path,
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

/** 页签三「巡检项基本信息」：全字段明细表 + 产品类型筛选 + 关键字搜索（对应 demo 的 items 视图） */
const ItemInfo: React.FC<ItemInfoProps> = ({
  productType,
  onProductTypeChange,
  keyword,
  onKeywordChange,
  refreshKey,
}) => {
  const [rows, setRows] = useState<InspectItem[]>([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(1);
  const [sortBy, setSortBy] = useState('submit_time');
  const [sortDir, setSortDir] = useState<'asc' | 'desc'>('desc');
  const [loading, setLoading] = useState(true);
  const toast = useToast();

  // 筛选条件变化时回到第一页
  useEffect(() => {
    setPage(1);
  }, [productType, keyword]);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    fetchItems({
      product_type: productType || undefined,
      keyword: keyword || undefined,
      sort_by: sortBy,
      sort_dir: sortDir,
      page,
      page_size: PAGE_SIZE,
    })
      .then((res) => {
        if (cancelled) return;
        setRows(res.records);
        setTotal(res.total);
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
  }, [productType, keyword, sortBy, sortDir, page, refreshKey, toast]);

  const handleSort = useCallback((key: string) => {
    setPage(1);
    setSortBy((prev) => {
      if (prev === key) {
        setSortDir((d) => (d === 'asc' ? 'desc' : 'asc'));
        return prev;
      }
      setSortDir('desc');
      return key;
    });
  }, []);

  const handleExport = useCallback(async () => {
    try {
      const res = await fetchItems({
        product_type: productType || undefined,
        keyword: keyword || undefined,
        sort_by: sortBy,
        sort_dir: sortDir,
        page: 1,
        page_size: 200,
      });
      downloadCsv(`巡检项基本信息_${stamp()}.csv`, CSV_HEADER, res.records.map(toCsvRow));
      toast(`已导出 ${res.records.length} 项`);
    } catch (e) {
      toast(`导出失败：${(e as Error).message}`, false);
    }
  }, [productType, keyword, sortBy, sortDir, toast]);

  return (
    <div className="grid">
      <Card span={12}>
        <div className="toolbar">
          <Chips options={PRODUCT_TYPES} value={productType} onChange={onProductTypeChange} />
          <input
            className="input"
            value={keyword}
            onChange={(e) => onKeywordChange(e.target.value)}
            placeholder="搜索 检查项ID / 名称 / 模块 / 型号 / 产品类型 / 提交人 / 工号 …"
          />
          <span className="count">共 {total} 项</span>
          <button className="btn ghost" onClick={handleExport}>
            导出 CSV
          </button>
        </div>

        <DataTable
          columns={columns}
          rows={rows}
          rowKey={(r) => r.item_id}
          total={total}
          page={page}
          pageSize={PAGE_SIZE}
          sortBy={sortBy}
          sortDir={sortDir}
          onSort={handleSort}
          onPageChange={setPage}
          emptyText={loading ? '加载中…' : '没有匹配的巡检项，试试调整产品类型或搜索关键字'}
          minWidth={2180}
        />
      </Card>
    </div>
  );
};

export default ItemInfo;

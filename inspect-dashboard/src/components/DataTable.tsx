import React from 'react';

export interface Column<T> {
  /** 服务端排序字段名（对应后端 sort_by 白名单）；不传则该列不可排序 */
  sortKey?: string;
  /** 表头文案 */
  title: string;
  /** 单元格渲染函数 */
  render: (row: T) => React.ReactNode;
}

export interface DataTableProps<T> {
  columns: Column<T>[];
  rows: T[];
  rowKey: (row: T) => string;
  total: number;
  page: number;
  pageSize: number;
  sortBy?: string;
  sortDir?: 'asc' | 'desc';
  onSort?: (sortKey: string) => void;
  /** 不传则不渲染分页器（如「最新更新的巡检项」一次展示全部） */
  onPageChange?: (page: number) => void;
  emptyText?: string;
  minWidth?: number;
  /** 表格最大高度（px），demo 中明细表为 560，其余不限 */
  maxHeight?: number | null;
}

/**
 * demo 风格的表格 + 分页器：吸顶表头、可排序、斑马悬停、胶囊徽标。
 * 排序与分页均为服务端行为（受控）。
 */
export function DataTable<T>({
  columns,
  rows,
  rowKey,
  total,
  page,
  pageSize,
  sortBy,
  sortDir = 'asc',
  onSort,
  onPageChange,
  emptyText = '没有匹配的数据',
  minWidth = 1080,
  maxHeight = 560,
}: DataTableProps<T>) {
  const pages = Math.max(1, Math.ceil(total / pageSize));

  return (
    <>
      <div className="tbl-wrap" style={maxHeight === null ? { maxHeight: 'none' } : { maxHeight }}>
        <table style={{ minWidth }}>
          <thead>
            <tr>
              {columns.map((c) => (
                <th
                  key={c.title}
                  onClick={c.sortKey && onSort ? () => onSort(c.sortKey as string) : undefined}
                  style={c.sortKey && onSort ? undefined : { cursor: 'default' }}
                >
                  {c.title}
                  {c.sortKey && sortBy === c.sortKey && (
                    <span className="arw">{sortDir === 'asc' ? '▲' : '▼'}</span>
                  )}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td colSpan={columns.length}>
                  <div className="empty">
                    <div className="big">▤</div>
                    {emptyText}
                  </div>
                </td>
              </tr>
            ) : (
              rows.map((row) => (
                <tr key={rowKey(row)}>
                  {columns.map((c) => (
                    <td key={c.title}>{c.render(row)}</td>
                  ))}
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {pages > 1 && onPageChange && (
        <div className="pager">
          <span className="count">
            第 {page} / {pages} 页 · 共 {total} 项
          </span>
          <div className="pages">
            <button disabled={page <= 1} onClick={() => onPageChange(page - 1)}>
              上一页
            </button>
            {Array.from({ length: pages }, (_, i) => i + 1).map((p) => (
              <button
                key={p}
                className={p === page ? 'active' : ''}
                onClick={() => onPageChange(p)}
              >
                {p}
              </button>
            ))}
            <button disabled={page >= pages} onClick={() => onPageChange(page + 1)}>
              下一页
            </button>
          </div>
        </div>
      )}
    </>
  );
}

export default DataTable;

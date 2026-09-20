import React from 'react';
import { Table, Tag, Tooltip } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { InspectItem } from '../api/inspect';

export interface ItemTableProps {
  data: InspectItem[];
  total: number;
  loading: boolean;
  page: number;
  pageSize: number;
  onPageChange: (page: number, size: number) => void;
  /** 服务端排序回调；不传则表头不可排序 */
  onSortChange?: (sortBy: string, sortDir: 'asc' | 'desc') => void;
  sortBy?: string;
  sortDir?: 'asc' | 'desc';
  /** 页签四额外展示「提交时间」列 */
  showSubmitTime?: boolean;
}

const PRODUCT_TYPE_COLORS: Record<string, string> = {
  分布式: 'blue',
  闪存: 'purple',
  超融合: 'cyan',
  数据保护: 'green',
};

const dash = (v: unknown) => (v === null || v === undefined || v === '' ? '-' : (v as React.ReactNode));

/**
 * 巡检项明细表，页签三与页签四共用。
 *
 * 列定义对应 docs/巡检统计运营看板设计文档.md 6.2「表格字段」，
 * 排序与分页均为服务端行为（受控）。
 */
const ItemTable: React.FC<ItemTableProps> = ({
  data, total, loading, page, pageSize, onPageChange,
  onSortChange, sortBy, sortDir = 'asc', showSubmitTime = false,
}) => {
  const sortable = Boolean(onSortChange);
  const orderOf = (field: string) => {
    if (!sortable || sortBy !== field) return null;
    return sortDir === 'asc' ? ('ascend' as const) : ('descend' as const);
  };

  const columns: ColumnsType<InspectItem> = [
    { title: '检查项ID', dataIndex: 'item_id', width: 150, fixed: 'left', sorter: sortable, sortOrder: orderOf('item_id') },
    { title: '所属模块', dataIndex: 'module_name', width: 110, sorter: sortable, sortOrder: orderOf('module_name'), render: dash },
    { title: '检查项名称(中文)', dataIndex: 'item_name_cn', width: 190, ellipsis: true, sorter: sortable, sortOrder: orderOf('item_name_cn') },
    { title: '检查项名称(英文)', dataIndex: 'item_name_en', width: 210, ellipsis: true, render: dash },
    { title: '检查分类', dataIndex: 'check_category', width: 110, render: dash },
    { title: '检查项分类', dataIndex: 'item_category', width: 110, render: dash },
    { title: '版本范围', dataIndex: 'version_range', width: 180, render: dash },
    { title: '产品型号', dataIndex: 'product_model', width: 150, render: dash },
    {
      title: '产品类型',
      dataIndex: 'product_type',
      width: 100,
      render: (v: string | null) => (v ? <Tag color={PRODUCT_TYPE_COLORS[v] || 'default'}>{v}</Tag> : '-'),
    },
    {
      title: 'OMRP链接',
      dataIndex: 'omrp_link',
      width: 90,
      render: (v: string | null) => (v
        ? <a href={v} target="_blank" rel="noopener noreferrer">查看</a>
        : '-'),
    },
    {
      title: '推送/非推送',
      dataIndex: 'is_push',
      width: 110,
      sorter: sortable,
      sortOrder: orderOf('is_push'),
      render: (v: number | null) => (v === 1
        ? <Tag color="green">推送</Tag>
        : <Tag>非推送</Tag>),
    },
    {
      title: '现网耗时',
      dataIndex: 'onnet_cost_seconds',
      width: 100,
      align: 'right',
      sorter: sortable,
      sortOrder: orderOf('onnet_cost_seconds'),
      render: (v: number | null) => (v === null || v === undefined ? '-' : `${v.toFixed(1)} s`),
    },
    {
      title: '代码行数',
      dataIndex: 'code_lines',
      width: 110,
      align: 'right',
      sorter: sortable,
      sortOrder: orderOf('code_lines'),
      render: (v: number | null) => (v === null || v === undefined ? '-' : v.toLocaleString()),
    },
    {
      title: '最新提交人',
      dataIndex: 'emp_name',
      width: 150,
      sorter: sortable,
      sortOrder: orderOf('emp_name'),
      render: (_: unknown, row) => (
        <span>
          {row.emp_name || '-'}
          {row.emp_no && <span style={{ color: '#8c8c8c', marginLeft: 6 }}>{row.emp_no}</span>}
        </span>
      ),
    },
    {
      title: '提交人部门',
      dataIndex: 'dept_path',
      width: 230,
      ellipsis: true,
      render: (v: string | null, row) => (v
        ? <Tooltip title={row.dept_path_full || v}><span>{v}</span></Tooltip>
        : '-'),
    },
  ];

  if (showSubmitTime) {
    columns.push({
      title: '提交时间',
      dataIndex: 'submit_time',
      width: 170,
      sorter: sortable,
      sortOrder: orderOf('submit_time'),
      render: dash,
    });
  }

  return (
    <Table
      columns={columns}
      dataSource={data}
      rowKey="item_id"
      loading={loading}
      size="small"
      scroll={{ x: showSubmitTime ? 2350 : 2180 }}
      onChange={(pagination, _filters, sorter) => {
        onPageChange(pagination.current || 1, pagination.pageSize || pageSize);
        if (!onSortChange) return;
        const single = Array.isArray(sorter) ? sorter[0] : sorter;
        if (single && single.field && single.order) {
          onSortChange(String(single.field), single.order === 'ascend' ? 'asc' : 'desc');
        }
      }}
      pagination={{
        current: page,
        pageSize,
        total,
        showSizeChanger: true,
        showTotal: (t) => `共 ${t} 项`,
      }}
    />
  );
};

export default ItemTable;

import React from 'react';
import { Table, Tag, Tooltip } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { DetailRecord } from '../api/stats';

const CATEGORY_COLORS: Record<string, string> = {
  infrastructure: 'blue',
  application: 'green',
  database: 'purple',
  middleware: 'orange',
  network: 'cyan',
  security: 'red',
};

const columns: ColumnsType<DetailRecord> = [
  { title: '用户', dataIndex: 'user_name', width: 80, fixed: 'left' },
  { title: '巡检类型', dataIndex: 'inspect_type', width: 120 },
  { title: '目标', dataIndex: 'inspect_target', width: 140, ellipsis: true,
    render: (v) => <Tooltip title={v}>{v}</Tooltip> },
  {
    title: '分类', dataIndex: 'category', width: 90,
    render: (c: string) => <Tag color={CATEGORY_COLORS[c] || 'default'}>{c}</Tag>,
  },
  { title: 'OMRP', dataIndex: 'omrp_address', width: 180, ellipsis: true },
  { title: '部门', dataIndex: 'department', width: 100 },
  { title: 'PDU', dataIndex: 'pdu', width: 100 },
  { title: '代码行数', dataIndex: 'code_lines', width: 80, align: 'right' },
  { title: '生成时间', dataIndex: 'generated_at', width: 160 },
];

interface Props {
  data: DetailRecord[];
  total: number;
  loading: boolean;
  page: number;
  pageSize: number;
  onPageChange: (page: number, size: number) => void;
}

const DetailTable: React.FC<Props> = ({ data, total, loading, page, pageSize, onPageChange }) => (
  <Table
    columns={columns}
    dataSource={data}
    rowKey="track_id"
    loading={loading}
    size="small"
    scroll={{ x: 1100 }}
    pagination={{
      current: page,
      pageSize,
      total,
      showSizeChanger: true,
      showTotal: (t) => `共 ${t} 条`,
      onChange: onPageChange,
    }}
  />
);

export default DetailTable;

import React, { useEffect, useState } from 'react';
import { Card, Form, Select, DatePicker, Button, Space, Row, Col } from 'antd';
import { SearchOutlined, ExportOutlined } from '@ant-design/icons';
import DetailTable from '../components/DetailTable';
import { fetchDetail, DetailRecord } from '../api/stats';
import dayjs from 'dayjs';

const { RangePicker } = DatePicker;

const CATEGORIES = ['infrastructure', 'application', 'database', 'middleware', 'network', 'security'];

const DetailQuery: React.FC = () => {
  const [loading, setLoading] = useState(false);
  const [data, setData] = useState<DetailRecord[]>([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(20);
  const [filters, setFilters] = useState<Record<string, any>>({});
  const [form] = Form.useForm();

  const doQuery = (p = page, ps = pageSize) => {
    setLoading(true);
    const params: any = { page: p, page_size: ps };
    if (filters.user_id) params.user_id = filters.user_id;
    if (filters.type) params.type = filters.type;
    if (filters.category) params.category = filters.category;
    if (filters.start_date) params.start_date = filters.start_date;
    if (filters.end_date) params.end_date = filters.end_date;

    fetchDetail(params)
      .then((r) => { setData(r.records); setTotal(r.total); })
      .finally(() => setLoading(false));
  };

  const onSearch = (values: any) => {
    const f: any = {};
    if (values.user_id) f.user_id = values.user_id;
    if (values.type) f.type = values.type;
    if (values.category) f.category = values.category;
    if (values.dateRange?.[0]) f.start_date = values.dateRange[0].format('YYYY-MM-DD');
    if (values.dateRange?.[1]) f.end_date = values.dateRange[1].format('YYYY-MM-DD');
    setFilters(f);
    setPage(1);
    doQuery(1, pageSize);
  };

  useEffect(() => { doQuery(); }, []);

  return (
    <div>
      <Card size="small" style={{ marginBottom: 16 }}>
        <Form form={form} layout="inline" onFinish={onSearch} style={{ flexWrap: 'wrap', gap: 8 }}>
          <Form.Item name="user_id">
            <Select
              showSearch allowClear placeholder="用户ID"
              style={{ width: 150 }}
              options={[]}
            />
          </Form.Item>
          <Form.Item name="type">
            <Select
              showSearch allowClear placeholder="巡检类型"
              style={{ width: 150 }}
              options={[]}
            />
          </Form.Item>
          <Form.Item name="category">
            <Select allowClear placeholder="分类" style={{ width: 130 }}
              options={CATEGORIES.map((c) => ({ value: c, label: c }))}
            />
          </Form.Item>
          <Form.Item name="dateRange">
            <RangePicker />
          </Form.Item>
          <Form.Item>
            <Space>
              <Button type="primary" htmlType="submit" icon={<SearchOutlined />}>查询</Button>
              <Button icon={<ExportOutlined />}>导出</Button>
            </Space>
          </Form.Item>
        </Form>
      </Card>

      <Card title="生成明细">
        <DetailTable
          data={data} total={total} loading={loading}
          page={page} pageSize={pageSize}
          onPageChange={(p, ps) => { setPage(p); setPageSize(ps); doQuery(p, ps); }}
        />
      </Card>
    </div>
  );
};

export default DetailQuery;

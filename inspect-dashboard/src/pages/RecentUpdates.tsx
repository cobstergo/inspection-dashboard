import React, { useEffect, useState } from 'react';
import { Alert, Card, DatePicker, Typography } from 'antd';
import dayjs, { Dayjs } from 'dayjs';
import FilterBar from '../components/FilterBar';
import ItemTable from '../components/ItemTable';
import { fetchRecentItems } from '../api/inspect';
import type { InspectItem } from '../api/inspect';

const { RangePicker } = DatePicker;

const DEFAULT_DAYS = 14;

/**
 * 页签四「最新更新的巡检项」：在基本信息基础上增加「提交时间」，
 * 按提交时间倒序，并支持时间范围筛选。
 * 对应 docs/巡检统计运营看板设计文档.md 第 7 章。
 */
const RecentUpdates: React.FC = () => {
  const [productType, setProductType] = useState('');
  const [keyword, setKeyword] = useState('');
  const [range, setRange] = useState<[Dayjs, Dayjs]>([
    dayjs().subtract(DEFAULT_DAYS - 1, 'day'),
    dayjs(),
  ]);
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(20);
  const [sortBy, setSortBy] = useState('submit_time');
  const [sortDir, setSortDir] = useState<'asc' | 'desc'>('desc');

  const [data, setData] = useState<InspectItem[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    fetchRecentItems({
      product_type: productType || undefined,
      keyword: keyword || undefined,
      start_date: range[0].format('YYYY-MM-DD'),
      end_date: range[1].format('YYYY-MM-DD'),
      sort_by: sortBy,
      sort_dir: sortDir,
      page,
      page_size: pageSize,
    })
      .then((res) => {
        if (cancelled) return;
        setData(res.records);
        setTotal(res.total);
      })
      .catch((e: Error) => { if (!cancelled) setError(e.message); })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
  }, [productType, keyword, range, sortBy, sortDir, page, pageSize]);

  return (
    <div>
      <div style={{ marginBottom: 12 }}>
        <Typography.Text type="secondary">
          近期提交/变更动态 · 按提交时间倒序
        </Typography.Text>
      </div>

      {error && <Alert type="error" showIcon message="数据加载失败" description={error} style={{ marginBottom: 16 }} />}

      <FilterBar
        productType={productType}
        onProductTypeChange={(v) => { setProductType(v); setPage(1); }}
        keyword={keyword}
        onKeywordChange={(v) => { setKeyword(v); setPage(1); }}
        extra={(
          <RangePicker
            value={range}
            allowClear={false}
            onChange={(dates) => {
              if (dates && dates[0] && dates[1]) {
                setRange([dates[0], dates[1]]);
                setPage(1);
              }
            }}
          />
        )}
      />

      <Card size="small" style={{ borderRadius: 8 }} styles={{ body: { padding: 0 } }}>
        <ItemTable
          data={data}
          total={total}
          loading={loading}
          page={page}
          pageSize={pageSize}
          sortBy={sortBy}
          sortDir={sortDir}
          showSubmitTime
          onPageChange={(p, s) => { setPage(p); setPageSize(s); }}
          onSortChange={(by, dir) => { setSortBy(by); setSortDir(dir); setPage(1); }}
        />
      </Card>
    </div>
  );
};

export default RecentUpdates;

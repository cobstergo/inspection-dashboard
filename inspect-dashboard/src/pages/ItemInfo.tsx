import React, { useEffect, useState } from 'react';
import { Alert, Card, Typography } from 'antd';
import FilterBar from '../components/FilterBar';
import ItemTable from '../components/ItemTable';
import { fetchItems } from '../api/inspect';
import type { InspectItem } from '../api/inspect';

/**
 * 页签三「巡检项基本信息」：全字段明细表 + 产品类型筛选 + 关键字搜索。
 * 对应 docs/巡检统计运营看板设计文档.md 第 6 章。
 */
const ItemInfo: React.FC = () => {
  const [productType, setProductType] = useState('');
  const [keyword, setKeyword] = useState('');
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(20);
  const [sortBy, setSortBy] = useState('item_id');
  const [sortDir, setSortDir] = useState<'asc' | 'desc'>('asc');

  const [data, setData] = useState<InspectItem[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    fetchItems({
      product_type: productType || undefined,
      keyword: keyword || undefined,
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
  }, [productType, keyword, sortBy, sortDir, page, pageSize]);

  return (
    <div>
      <div style={{ marginBottom: 12 }}>
        <Typography.Text type="secondary">
          巡检项全字段明细 · 支持产品类型筛选、关键字搜索与列排序
        </Typography.Text>
      </div>

      {error && <Alert type="error" showIcon message="数据加载失败" description={error} style={{ marginBottom: 16 }} />}

      <FilterBar
        productType={productType}
        onProductTypeChange={(v) => { setProductType(v); setPage(1); }}
        keyword={keyword}
        onKeywordChange={(v) => { setKeyword(v); setPage(1); }}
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
          onPageChange={(p, s) => { setPage(p); setPageSize(s); }}
          onSortChange={(by, dir) => { setSortBy(by); setSortDir(dir); setPage(1); }}
        />
      </Card>
    </div>
  );
};

export default ItemInfo;

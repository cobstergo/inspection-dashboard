import React from 'react';
import { Input, Segmented, Space } from 'antd';
import { PRODUCT_TYPES } from '../api/inspect';

export interface FilterBarProps {
  /** 产品类型，空字符串表示「全部」 */
  productType: string;
  onProductTypeChange: (value: string) => void;
  keyword: string;
  onKeywordChange: (value: string) => void;
  /** 右侧附加控件，如时间范围选择 */
  extra?: React.ReactNode;
}

/**
 * 页签三 / 页签四共用的筛选栏：产品类型胶囊单选 + 关键字搜索。
 */
const FilterBar: React.FC<FilterBarProps> = ({
  productType, onProductTypeChange, keyword, onKeywordChange, extra,
}) => (
  <div style={{
    display: 'flex', flexWrap: 'wrap', gap: 12,
    alignItems: 'center', justifyContent: 'space-between', marginBottom: 16,
  }}>
    <Space wrap>
      <Segmented
        value={productType || '全部'}
        onChange={(value) => onProductTypeChange(String(value) === '全部' ? '' : String(value))}
        options={['全部', ...PRODUCT_TYPES]}
      />
      <Input.Search
        placeholder="搜索 ID / 名称 / 模块 / 型号 / 版本 / 提交人 / 工号"
        allowClear
        style={{ width: 340 }}
        value={keyword}
        onChange={(e) => onKeywordChange(e.target.value)}
      />
    </Space>
    {extra}
  </div>
);

export default FilterBar;

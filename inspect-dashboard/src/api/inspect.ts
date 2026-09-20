import api from './client';

/* ==================== 类型定义（与后端 snake_case 对齐） ==================== */

export interface NameValue {
  name: string;
  value: number;
}

export interface DailyPoint {
  date: string;
  label: string;
  count: number;
}

export interface DailySeries {
  range_days: number;
  current: DailyPoint[];
  previous: DailyPoint[];
}

export interface QuarterPoint {
  quarter: string;
  added: number;
  active_count: number;
}

export interface InspectKpi {
  total_items: number;
  active_items: number;
  active_rate: number;
  product_type_count: number;
  department_count: number;
  total_code_lines: number;
  avg_code_lines: number;
}

/** 页签一「巡检项统计」 */
export interface InspectOverview {
  kpi: InspectKpi;
  product_types: NameValue[];
  departments: NameValue[];
  modules: NameValue[];
  versions: NameValue[];
  daily: DailySeries;
  quarters: QuarterPoint[];
}

export interface OpsMetric {
  key: string;
  name: string;
  current: number;
  previous: number;
  change: number;
  change_pct: number;
  is_up: boolean;
  unit: string;
  note: string;
}

/** 页签二「运营对比分析」 */
export interface OpsComparison {
  current_period: string | null;
  previous_period: string | null;
  metrics: OpsMetric[];
}

/** 巡检项明细行（页签三 / 页签四共用） */
export interface InspectItem {
  item_id: string;
  module_code: string | null;
  module_name: string | null;
  item_name_cn: string;
  item_name_en: string | null;
  check_category: string | null;
  item_category: string | null;
  version_range: string | null;
  product_model: string | null;
  product_type: string | null;
  omrp_link: string | null;
  is_push: number | null;
  onnet_cost_seconds: number | null;
  code_lines: number | null;
  is_active: number | null;
  emp_no: string | null;
  emp_name: string | null;
  dept_name: string | null;
  dept_path: string | null;
  dept_path_full: string | null;
  submit_time: string | null;
}

export interface PageResult<T> {
  total: number;
  page: number;
  page_size: number;
  records: T[];
}

export interface ItemQuery {
  product_type?: string;
  keyword?: string;
  sort_by?: string;
  sort_dir?: 'asc' | 'desc';
  page?: number;
  page_size?: number;
  start_date?: string;
  end_date?: string;
}

/* ==================== 常量 ==================== */

/** 产品类型固定口径 */
export const PRODUCT_TYPES = ['分布式', '闪存', '超融合', '数据保护'];

/** 时间范围快捷选项（与后端 range 参数一致） */
export const RANGE_OPTIONS = [
  { label: '近7天', value: 7 },
  { label: '近14天', value: 14 },
  { label: '近30天', value: 30 },
  { label: '本季度', value: 90 },
];

/* ==================== 接口方法 ==================== */

/** 页签一：巡检项统计聚合数据 */
export async function fetchOverview(range = 14): Promise<InspectOverview> {
  const { data } = await api.get('/stats/overview', { params: { range } });
  return data.data as InspectOverview;
}

/** 页签二：运营指标期间环比 */
export async function fetchOpsComparison(): Promise<OpsComparison> {
  const { data } = await api.get('/stats/ops-comparison');
  return data.data as OpsComparison;
}

/** 页签三：巡检项基本信息 */
export async function fetchItems(params: ItemQuery): Promise<PageResult<InspectItem>> {
  const { data } = await api.get('/items', { params });
  return data.data as PageResult<InspectItem>;
}

/** 页签四：最新更新的巡检项 */
export async function fetchRecentItems(params: ItemQuery): Promise<PageResult<InspectItem>> {
  const { data } = await api.get('/items/recent', { params });
  return data.data as PageResult<InspectItem>;
}

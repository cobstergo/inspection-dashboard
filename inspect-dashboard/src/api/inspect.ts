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
  /** 各部门巡检项数量：按巡检项所属部门分组 */
  departments: NameValue[];
  versions: NameValue[];
  daily: DailySeries;
  quarters: QuarterPoint[];
}

export interface OpsMetric {
  key: string;
  name: string;
  /** 本期值；未知为 null（如目标人数 —— 业务目标，无法从提交记录推出，库里就是 NULL） */
  current: number | null;
  /** 上期值；无上期或未知为 null */
  previous: number | null;
  /** 变化量；任一期未知为 null */
  change: number | null;
  /** 环比（%）；上期未知或为 0 时为 null */
  change_pct: number | null;
  /** 是否上升；变化量未知时为 null */
  is_up: boolean | null;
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
  /** 巡检项所属部门编码（来自上报人的部门） */
  dept_id: string | null;
  /** 巡检项所属部门名称（来自上报人的部门） */
  dept_name: string | null;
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
  /** 最新提交人所在部门名称（employee.dept_name） */
  emp_dept_name: string | null;
  submit_time: string | null;
}

export interface PageResult<T> {
  total: number;
  page: number;
  page_size: number;
  records: T[];
}

/** 提交人排行中的单个提交人 */
export interface TopSubmitter {
  /** 工号 */
  emp_no: string;
  /** 姓名；员工表无记录时后端回退为工号 */
  emp_name: string;
  /** 所属部门名称，未维护时为 null */
  dept_name: string | null;
  /** 周期内提交次数 */
  count: number;
  /** 占周期内提交总量的比例（%） */
  share: number;
}

/** 「提交人排行」响应 */
export interface TopSubmitters {
  /** 统计维度 */
  dimension: 'week' | 'month' | 'quarter';
  /** 周期起始日期 yyyy-MM-dd */
  start_date: string;
  /** 周期结束日期 yyyy-MM-dd（即今天） */
  end_date: string;
  /** 周期内提交总次数 */
  total_count: number;
  /** 按提交量降序的提交人列表 */
  submitters: TopSubmitter[];
}

/** 提交人排行的时间维度 */
export const SUBMITTER_DIMS = [
  { label: '周', value: 'week' },
  { label: '月', value: 'month' },
  { label: '季', value: 'quarter' },
] as const;

/** 时间维度对应的中文口径名 */
export const SUBMITTER_DIM_LABELS: Record<string, string> = {
  week: '本周',
  month: '本月',
  quarter: '本季度',
};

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

/** 产品类型固定口径（前端筛选与后端分组口径一致） */
export const PRODUCT_TYPES = ['分布式', '闪存', '超融合', '数据保护'];

/* ==================== 接口方法 ==================== */

/**
 * 页签一「巡检项统计」：KPI 卡片与各图表数据集。
 *
 * @param range       时间范围（天），仅支持 7 / 14 / 30 / 90，越界时后端返回 1001
 * @param productType 产品类型筛选，空表示全部；传入后 KPI 与全部图表均只统计该类型
 * @returns 聚合结果，含 KPI、领域/部门/版本分布、每日与季度序列
 */
export async function fetchOverview(range = 14, productType?: string): Promise<InspectOverview> {
  const { data } = await api.get('/stats/overview', {
    params: { range, product_type: productType || undefined },
  });
  return data.data as InspectOverview;
}

/**
 * 页签二「运营对比分析」：取最近两个统计期间的指标环比。
 *
 * @returns 本期、上期与 7 项运营指标的对比明细
 */
export async function fetchOpsComparison(): Promise<OpsComparison> {
  const { data } = await api.get('/stats/ops-comparison');
  return data.data as OpsComparison;
}

/**
 * 「提交人排行」：当前周期内提交量最高的提交人。
 *
 * @param dim         统计维度，week / month / quarter
 * @param productType 产品类型筛选，空表示全部
 * @param limit       最多返回条数，默认 10
 * @returns 周期起止、提交总量与按提交量降序的提交人列表
 */
export async function fetchTopSubmitters(
  dim: string,
  productType?: string,
  limit = 10
): Promise<TopSubmitters> {
  const { data } = await api.get('/stats/top-submitters', {
    params: { dim, product_type: productType || undefined, limit },
  });
  return data.data as TopSubmitters;
}

/**
 * 页签三「巡检项基本信息」：全字段分页明细。
 *
 * @param params 筛选、搜索、排序与分页参数
 * @returns 分页结果，records 为巡检项明细
 */
export async function fetchItems(params: ItemQuery): Promise<PageResult<InspectItem>> {
  const { data } = await api.get('/items', { params });
  return data.data as PageResult<InspectItem>;
}

/**
 * 页签四「最新更新的巡检项」：按提交时间倒序的分页明细。
 *
 * @param params 同上，另支持 start_date / end_date 限定提交时间范围
 * @returns 分页结果，records 含最新提交时间
 */
export async function fetchRecentItems(params: ItemQuery): Promise<PageResult<InspectItem>> {
  const { data } = await api.get('/items/recent', { params });
  return data.data as PageResult<InspectItem>;
}

import axios from 'axios';
import dayjs from 'dayjs';

const api = axios.create({
  baseURL: '/api/v1',
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
});

// 响应拦截
api.interceptors.response.use(
  (res) => {
    if (res.data?.code !== 0) {
      console.error('API Error:', res.data);
    }
    return res;
  },
  (err) => {
    console.error('Network Error:', err);
    return Promise.reject(err);
  }
);

// ---- 类型定义 ----

export interface KPIData {
  total_generations: number;
  total_code_lines: number;
  avg_code_lines: number;
  active_users: number;
  active_teams: number;
  active_departments: number;
  active_pdus: number;
  active_omrp_instances: number;
  inspect_types_count: number;
  coverage: Record<string, number>;
}

export interface UserRankItem {
  rank: number;
  user_id: string;
  user_name: string;
  team: string;
  count: number;
  last_generated_at: string;
  favorite_type: string;
}

export interface TypeStatItem {
  type: string;
  display_name: string;
  category: string;
  count: number;
  user_count: number;
  avg_per_user: number;
}

export interface OmrpStatItem {
  omrp_address: string;
  generation_count: number;
  total_code_lines: number;
  avg_code_lines: number;
  active_users: number;
  favorite_type: string;
  last_generated_at: string;
}

export interface OrgStatItem {
  name: string;
  generation_count: number;
  total_code_lines: number;
  avg_code_lines: number;
  active_users: number;
}

export interface TrendPoint {
  date: string;
  count: number;
  unique_users: number;
}

export interface DetailRecord {
  track_id: string;
  inspect_id: string;
  user_id: string;
  user_name: string;
  team: string;
  department: string;
  pdu: string;
  inspect_type: string;
  inspect_target: string;
  category: string;
  omrp_address: string;
  responsibility_area: string;
  code_lines: number;
  generated_at: string;
}

export interface PageResult<T> {
  total: number;
  page: number;
  page_size: number;
  records: T[];
}

// ---- API 方法 ----

export async function fetchSummary(params?: { start_date?: string; end_date?: string }) {
  const { data } = await api.get('/stats/summary', { params });
  return data.data as KPIData;
}

export async function fetchByUser(params?: { start_date?: string; end_date?: string; top_n?: number }) {
  const { data } = await api.get('/stats/by-user', { params });
  return data.data as { ranking: UserRankItem[] };
}

export async function fetchByType(params?: { start_date?: string; end_date?: string }) {
  const { data } = await api.get('/stats/by-type', { params });
  return data.data as { types: TypeStatItem[] };
}

export async function fetchByOmrp(params?: { start_date?: string; end_date?: string; top_n?: number }) {
  const { data } = await api.get('/stats/by-omrp', { params });
  return data.data as { omrp_stats: OmrpStatItem[] };
}

export async function fetchByDepartment(params?: { start_date?: string; end_date?: string }) {
  const { data } = await api.get('/stats/by-department', { params });
  return data.data as OrgStatItem[];
}

export async function fetchByPdu(params?: { start_date?: string; end_date?: string }) {
  const { data } = await api.get('/stats/by-pdu', { params });
  return data.data as OrgStatItem[];
}

export async function fetchByResponsibility(params?: { start_date?: string; end_date?: string }) {
  const { data } = await api.get('/stats/by-responsibility', { params });
  return data.data as OrgStatItem[];
}

export async function fetchByTeam(params?: { start_date?: string; end_date?: string }) {
  const { data } = await api.get('/stats/by-team', { params });
  return data.data as OrgStatItem[];
}

export async function fetchTrend(params?: {
  granularity?: string; start_date?: string; end_date?: string; user_id?: string;
}) {
  const { data } = await api.get('/stats/trend', { params });
  return data.data as { granularity: string; points: TrendPoint[] };
}

export async function fetchDetail(params: {
  page?: number; page_size?: number;
  user_id?: string; type?: string; category?: string;
  start_date?: string; end_date?: string;
}) {
  const { data } = await api.get('/stats/detail', { params });
  return data.data as PageResult<DetailRecord>;
}

// 时间范围快捷工具
export function defaultDateRange() {
  return {
    start_date: dayjs().subtract(30, 'day').format('YYYY-MM-DD'),
    end_date: dayjs().format('YYYY-MM-DD'),
  };
}

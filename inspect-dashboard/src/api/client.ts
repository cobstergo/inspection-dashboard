import axios from 'axios';

/**
 * 统一 axios 实例。
 *
 * 后端信封为 { code, message, data }，code=0 表示成功。
 * 业务错误码（code !== 0）统一 reject，便于页面做错误态；
 * 旧实现只打 console 并照常返回 undefined，页面拿不到任何错误信号。
 */
const api = axios.create({
  baseURL: '/api/v1',
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
});

api.interceptors.response.use(
  (res) => {
    const body = res.data;
    if (body && typeof body.code === 'number' && body.code !== 0) {
      return Promise.reject(new Error(body.message || `接口返回错误码 ${body.code}`));
    }
    return res;
  },
  (err) => Promise.reject(err)
);

export default api;

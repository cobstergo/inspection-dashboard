/**
 * 时间展示工具。
 *
 * ## 契约
 * 后端把所有时间戳**按 UTC 存储**，并以 `yyyy-MM-dd HH:mm:ss`（不带时区后缀）返回。
 * 这样做的原因见 `DateRanges` 的类注释：地端巡检脚本可能来自任何时区的机器，
 * 只有统一 UTC 才能正确比较先后、正确统计「最近 7 天」。
 *
 * ## 因此
 * 直接渲染后端返回的字符串会让本机时间「少 8 小时」（东八区）或「多几小时」，
 * 展示与导出前一律先经过这里换算成本地时间。
 */

/** 后端时间戳的格式：`yyyy-MM-dd HH:mm:ss`（UTC） */
const BACKEND_PATTERN = /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/;

/**
 * 把后端的 UTC 时间戳解析成 Date 对象。
 *
 * 非该格式的输入（例如后端将来改成带 `Z` 的 ISO-8601）交给 `Date` 自己解析，
 * 解析不出来则返回 null，由调用方决定展示什么 —— 不抛异常，避免一个坏字段炸掉整张表。
 *
 * @param utc 后端返回的时间戳
 * @returns 对应的 Date；无法解析时为 null
 */
const parseUtc = (utc: string): Date | null => {
  const text = utc.trim();
  const normalized = BACKEND_PATTERN.test(text) ? `${text.replace(' ', 'T')}Z` : text;
  const parsed = new Date(normalized);
  return Number.isNaN(parsed.getTime()) ? null : parsed;
};

/** 两位补零 */
const pad = (n: number) => (n < 10 ? `0${n}` : `${n}`);

/**
 * 把后端的 UTC 时间戳格式化为**本地** `yyyy-MM-dd HH:mm:ss`。
 *
 * @param utc 后端返回的时间戳，可为空
 * @param fallback 空值或无法解析时的占位符
 * @returns 本地时间字符串
 */
export const formatLocalDateTime = (utc: string | null | undefined, fallback = '-'): string => {
  if (!utc) return fallback;
  const date = parseUtc(utc);
  if (!date) return fallback;
  return (
    `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}` +
    ` ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
  );
};

/**
 * 把后端的 UTC 时间戳格式化为**本地**日期 `yyyy-MM-dd`。
 *
 * @param utc 后端返回的时间戳，可为空
 * @param fallback 空值或无法解析时的占位符
 * @returns 本地日期字符串
 */
export const formatLocalDate = (utc: string | null | undefined, fallback = '-'): string => {
  if (!utc) return fallback;
  const date = parseUtc(utc);
  if (!date) return fallback;
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
};

/**
 * 拆成本地「日期 + 时分秒」两段，供表格里分色展示。
 *
 * @param utc 后端返回的时间戳，可为空
 * @returns `date` 为本地日期、`time` 为本地时分秒；空值时两者都是占位符
 */
export const splitLocalDateTime = (
  utc: string | null | undefined,
  fallback = '-'
): { date: string; time: string } => {
  const text = formatLocalDateTime(utc, '');
  if (!text) return { date: fallback, time: '' };
  const [date, time] = text.split(' ');
  return { date, time };
};

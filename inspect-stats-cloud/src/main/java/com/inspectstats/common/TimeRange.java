package com.inspectstats.common;

/**
 * 查询时间区间（<b>右开</b>）。
 *
 * <p>统计口径统一是半开区间 {@code [start, end)}：这样「当天 23:59:59 的数据」不会因为
 * 上界写成当天 00:00:00 而漏掉。边界用 {@code yyyy-MM-dd HH:mm:ss} 字符串，
 * 一套格式同时适配 SQLite（TEXT，字典序即时间序）与 PostgreSQL（字面量隐式转换）。</p>
 *
 * <p><b>为什么收成一个对象</b>：这两个边界永远成对出现、顺序固定，之前每个 Mapper 方法都写成
 * 两个平铺的 {@code String} —— 调用点看不出谁是谁，传反了也能编译通过。收成对象后
 * 「起止」在调用点一眼可读，新增查询也不必再重复一遍两个参数。</p>
 *
 * @param start 下界（含），格式 {@code yyyy-MM-dd HH:mm:ss}（UTC）
 * @param end   上界（不含），格式同上
 */
public record TimeRange(String start, String end) {}

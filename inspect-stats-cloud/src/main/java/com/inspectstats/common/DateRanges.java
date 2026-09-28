package com.inspectstats.common;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Date range helpers for the inspection-item dashboard.
 *
 * <p><b>时间契约：库里存的一律是 UTC</b></p>
 * <p>地端巡检脚本可能跑在任何时区的机器上（现场设备、海外机房），如果各写各的本地时间，
 * 「最近 7 天活跃」「季度统计」这类按时间过滤的口径就会静默错位若干小时。因此：</p>
 * <ul>
 *   <li><b>落库值统一是 UTC</b>，格式 {@code yyyy-MM-dd HH:mm:ss}（无时区后缀，按约定解释为 UTC）；</li>
 *   <li>服务端自己产生的时间一律走 {@link #nowUtc()} / {@link #nowTimestamp()}，
 *       <b>不要用</b> {@code LocalDateTime.now()}（那是机器本地时间）；</li>
 *   <li>服务端自己的「今天」一律走 {@link #todayUtc()}，不要用 {@code LocalDate.now()}；</li>
 *   <li>上报报文里的 ISO-8601 时间<b>带偏移量</b>，{@link #parseIso8601(String)}
 *       会换算到 UTC 再落库，所以 {@code +08:00} 的 18:00 存进去是 10:00。</li>
 * </ul>
 * <p>前端展示时再把 UTC 换算成本地时间（见 {@code inspect-dashboard/src/utils/datetime.ts}）。</p>
 *
 * <p><b>为什么用字符串</b></p>
 * <p>查询边界刻意用 {@code yyyy-MM-dd HH:mm:ss} 字符串：SQLite 把时间存成 TEXT
 * （字典序比较即时间序），PostgreSQL 会把字面量隐式转成 TIMESTAMP —— 一套参数格式同时服务两种库。</p>
 *
 * <p>区间一律右开：{@code [start, end)}。</p>
 *
 * <p>所有入参日期都可能缺省，因此一律用 {@link Optional} 表达「没传」：
 * 缺省就走默认区间，而不是在方法里散写 {@code == null || isBlank()} 判断。</p>
 */
public final class DateRanges {
    /** 全局时区约定：UTC。改这里等于改数据契约，必须同步迁移历史数据与前端展示。 */
    private static final ZoneOffset ZONE = ZoneOffset.UTC;

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Pattern DATE_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

    private DateRanges() {}

    /**
     * 当前 UTC 时间。
     *
     * @return 不含时区后缀的 UTC 墙上时间；用 {@link #formatTimestamp(LocalDateTime)} 落库
     */
    public static LocalDateTime nowUtc() {
        return LocalDateTime.now(ZONE);
    }

    /**
     * 当前 UTC 时间戳，可直接落库。
     *
     * @return 形如 {@code 2026-09-27 10:05:00} 的 UTC 字符串
     */
    public static String nowTimestamp() {
        return formatTimestamp(nowUtc());
    }

    /**
     * 当前的 UTC 日期（服务端「今天」）。
     *
     * @return UTC 时区下的今天
     */
    public static LocalDate todayUtc() {
        return LocalDate.now(ZONE);
    }

    /**
     * Validates a {@code yyyy-MM-dd} date string.
     *
     * @param dateStr date string, may be null/blank (meaning "not supplied")
     * @throws IllegalArgumentException when supplied and malformed
     */
    public static void validate(String dateStr) {
        Texts.trimmed(dateStr)
                .filter(text -> !DATE_PATTERN.matcher(text).matches())
                .ifPresent(DateRanges::rejectFormat);
    }

    /**
     * 拒绝非法日期格式。
     *
     * @param value 非法取值
     */
    private static void rejectFormat(String value) {
        throw new IllegalArgumentException("Invalid date format: '" + value + "'. Expected yyyy-MM-dd");
    }

    /**
     * Inclusive lower bound as a timestamp string.
     *
     * @param dateStr         user supplied date (yyyy-MM-dd), may be null/blank
     * @param defaultDaysBack days to look back when {@code dateStr} is absent
     * @return timestamp string
     * @throws java.time.format.DateTimeParseException when {@code dateStr} is present but not a
     *         valid yyyy-MM-dd date; request paths should call {@link #validate} first so the
     *         caller receives a 400 instead of a 500
     */
    public static String startBound(String dateStr, int defaultDaysBack) {
        LocalDate from = Texts.trimmed(dateStr).map(LocalDate::parse).orElseGet(() -> todayUtc()
                .minusDays(defaultDaysBack));
        return from.atStartOfDay().format(TS_FMT);
    }

    /**
     * Exclusive upper bound as a timestamp string (user date + 1 day).
     *
     * @param dateStr user supplied date (yyyy-MM-dd), may be null/blank (defaults to tomorrow)
     * @return timestamp string
     * @throws java.time.format.DateTimeParseException when {@code dateStr} is present but not a
     *         valid yyyy-MM-dd date; request paths should call {@link #validate} first so the
     *         caller receives a 400 instead of a 500
     */
    public static String endBound(String dateStr) {
        LocalDate to = Texts.trimmed(dateStr)
                .map(text -> LocalDate.parse(text).plusDays(1))
                .orElseGet(() -> todayUtc().plusDays(1));
        return to.atStartOfDay().format(TS_FMT);
    }

    /**
     * 某一天的 00:00:00，用作**闭区间下界**。
     *
     * <p>统计查询统一用「[当天 00:00:00, 次日 00:00:00)」这类半开区间，
     * 边界字符串在这里生成，各服务不再自己持有格式化器。</p>
     *
     * @param date 日期
     * @return 形如 {@code 2026-09-27 00:00:00} 的字符串
     */
    public static String startOfDay(LocalDate date) {
        return date.atStartOfDay().format(TS_FMT);
    }

    /**
     * 某一天次日 00:00:00，用作**开区间上界**（右开，不会漏掉当天 23:59:59 的数据）。
     *
     * @param date 日期
     * @return 形如 {@code 2026-09-28 00:00:00} 的字符串
     */
    public static String endOfDayExclusive(LocalDate date) {
        return date.plusDays(1).atStartOfDay().format(TS_FMT);
    }

    /**
     * Shifts a timestamp string back by N days, keeping the same format.
     *
     * @param bound timestamp string produced by this class
     * @param days  days to subtract
     * @return shifted timestamp string
     */
    public static String minusDays(String bound, long days) {
        return LocalDateTime.parse(bound, TS_FMT).minusDays(days).format(TS_FMT);
    }

    /**
     * Formats a date as {@code yyyy-MM-dd}.
     *
     * @param date date to format
     * @return formatted date
     */
    public static String format(LocalDate date) {
        return date.format(DateTimeFormatter.ISO_LOCAL_DATE);
    }

    /**
     * 把时间格式化为 {@code yyyy-MM-dd HH:mm:ss}。
     *
     * <p>该格式同时适配两种存储：SQLite 直接存为 TEXT（字符串比较即时间比较），
     * PostgreSQL 由驱动隐式转换为 TIMESTAMP。</p>
     *
     * @param dateTime 待格式化的时间
     * @return 形如 2026-09-20 18:30:00 的字符串
     */
    public static String formatTimestamp(LocalDateTime dateTime) {
        return dateTime.format(TS_FMT);
    }

    /**
     * 把日期折算成季度标签，形如 {@code 2026-Q3}。
     *
     * <p>与看板「季度巡检项统计」的口径一致；季度无法用一条通用 SQL 表达
     * （SQLite 用 strftime、PostgreSQL 用 to_char），因此统一在 Java 侧完成。</p>
     *
     * @param date 日期
     * @return 形如 2026-Q3 的标签
     */
    public static String quarterLabel(LocalDate date) {
        return date.getYear() + "-Q" + ((date.getMonthValue() - 1) / 3 + 1);
    }

    /**
     * 某个季度的起始日（含）。
     *
     * @param date 该季度内的任意日期
     * @return 季度首日
     */
    public static LocalDate quarterStart(LocalDate date) {
        int firstMonth = ((date.getMonthValue() - 1) / 3) * 3 + 1;
        return LocalDate.of(date.getYear(), firstMonth, 1);
    }

    /**
     * 某个季度的结束边界（不含），即下一季度首日。
     *
     * @param date 该季度内的任意日期
     * @return 季度末日的次日
     */
    public static LocalDate quarterEndExclusive(LocalDate date) {
        return quarterStart(date).plusMonths(3);
    }

    /**
     * 解析上报报文中的 ISO-8601 时间字符串，并**换算到 UTC**。
     *
     * <p>依次尝试「带时区偏移」与「本地日期时间」两种形式（端上两种都可能上报），
     * 都解析失败或入参为空时退化为当前 UTC 时间 —— 调用方据此可以无条件拿到一个可用值。</p>
     *
     * <p><b>带偏移量的一定会换算</b>：{@code 2026-09-27T18:00:00+08:00} 解析出的是
     * 当天的 10:00（UTC），而不是 18:00。此前这里直接 {@code toLocalDateTime()} 丢掉了偏移量，
     * 现场上报（UTC）与服务端自己写的时间（本地）会混在同一个列里差 8 小时。</p>
     *
     * <p>不带偏移量的按 UTC 解释：报文里没有时区信息时，假定它已经是 UTC，
     * 而不是假定它是服务端所在时区 —— 后者会让同一份报文在不同部署环境下解析出不同的时刻。</p>
     *
     * @param isoStr ISO-8601 时间字符串，可为 null / 空白
     * @return UTC 墙上时间；无法解析时为当前 UTC 时间
     */
    public static LocalDateTime parseIso8601(String isoStr) {
        Optional<String> text = Texts.trimmed(isoStr);
        return text.flatMap(DateRanges::parseOffsetDateTime)
                // 没有偏移量（本地日期时间）时按 UTC 解释
                .or(() -> text.flatMap(DateRanges::parseLocalDateTime))
                .orElseGet(DateRanges::nowUtc);
    }

    /**
     * 按「带时区偏移」解析并换算到 UTC，失败就是没有值。
     *
     * @param value 非空时间字符串
     * @return UTC 墙上时间；格式不匹配时返回 {@link Optional#empty()}
     */
    private static Optional<LocalDateTime> parseOffsetDateTime(String value) {
        try {
            return Optional.of(OffsetDateTime.parse(value, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                    .withOffsetSameInstant(ZONE)
                    .toLocalDateTime());
        } catch (DateTimeParseException ignored) {
            return Optional.empty();
        }
    }

    /**
     * 按「本地日期时间」解析，失败就是没有值。
     *
     * @param value 非空时间字符串
     * @return 解析结果；格式不匹配时返回 {@link Optional#empty()}
     */
    private static Optional<LocalDateTime> parseLocalDateTime(String value) {
        try {
            return Optional.of(LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        } catch (DateTimeParseException ignored) {
            return Optional.empty();
        }
    }
}

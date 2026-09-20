package com.inspectstats.common;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/**
 * Date range helpers for the inspection-item dashboard.
 *
 * <p>Query bounds are produced as {@code yyyy-MM-dd HH:mm:ss} strings on purpose:
 * SQLite stores timestamps as TEXT (lexicographic comparison works) while
 * PostgreSQL implicitly casts the literal to TIMESTAMP — so one parameter format
 * serves both databases.</p>
 *
 * <p>Ranges are right-open: {@code [start, end)}.</p>
 */
public final class DateRanges {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Pattern DATE_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

    private DateRanges() {
    }

    /**
     * Validates a {@code yyyy-MM-dd} date string.
     *
     * @param dateStr date string, may be null
     * @throws IllegalArgumentException when non-null and malformed
     */
    public static void validate(String dateStr) {
        if (dateStr != null && !dateStr.isBlank() && !DATE_PATTERN.matcher(dateStr).matches()) {
            throw new IllegalArgumentException("Invalid date format: '" + dateStr + "'. Expected yyyy-MM-dd");
        }
    }

    /**
     * Inclusive lower bound as a timestamp string.
     *
     * @param dateStr         user supplied date, may be null/blank
     * @param defaultDaysBack days to look back when {@code dateStr} is absent
     * @return timestamp string
     */
    public static String startBound(String dateStr, int defaultDaysBack) {
        LocalDateTime from = (dateStr == null || dateStr.isBlank())
                ? LocalDate.now().minusDays(defaultDaysBack).atStartOfDay()
                : LocalDate.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE).atStartOfDay();
        return from.format(TS_FMT);
    }

    /**
     * Exclusive upper bound as a timestamp string (user date + 1 day).
     *
     * @param dateStr user supplied date, may be null/blank (defaults to tomorrow)
     * @return timestamp string
     */
    public static String endBound(String dateStr) {
        LocalDate to = (dateStr == null || dateStr.isBlank())
                ? LocalDate.now().plusDays(1)
                : LocalDate.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE).plusDays(1);
        return to.atStartOfDay().format(TS_FMT);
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
}

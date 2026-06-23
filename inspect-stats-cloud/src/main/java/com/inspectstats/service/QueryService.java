package com.inspectstats.service;

import com.inspectstats.dto.QueryResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Pattern;

/**
 * SQL 查询服务 — 安全校验 + 执行。
 *
 * <p>安全规则：</p>
 * <ul>
 *   <li>只允许 SELECT 和 WITH (CTE) 开头</li>
 *   <li>禁止多语句（分号）</li>
 *   <li>禁止危险关键词</li>
 *   <li>禁止注释绕过</li>
 *   <li>限制返回行数</li>
 * </ul>
 */
@Service
/**
 * 自定义 SQL 查询服务。
 *
 * <p>执行受限的 SQL 直查，返回结构化结果。</p>
 */
public class QueryService {

    private static final Logger log = LoggerFactory.getLogger(QueryService.class);

    /** 以 SELECT 或 WITH 开头 */
    private static final Pattern ALLOWED_START = Pattern.compile(
            "^\\s*(SELECT|WITH)\\s+.*", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    /** 禁止的关键词 */
    private static final Pattern DANGEROUS = Pattern.compile(
            "\\b(INSERT|UPDATE|DELETE|DROP|TRUNCATE|ALTER|CREATE|GRANT|REVOKE|REPLACE|MERGE|EXEC(UTE)?|CALL)\\b",
            Pattern.CASE_INSENSITIVE);

    /** 检测注释 */
    private static final Pattern COMMENT = Pattern.compile(
            "--|/\\*|\\*/");

    /** 检测分号 */
    private static final Pattern SEMICOLON = Pattern.compile(";");

    private final JdbcTemplate jdbcTemplate;

    public QueryService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 执行查询 SQL。
     */
    @SuppressWarnings("DataFlowIssue")
    /**
     * 执行 SQL 查询。
     *
     * @param sql     SQL 语句
     * @param maxRows 最大返回行数
     * @return 查询结果（列名 + 数据行 + 行数 + 耗时）
     */
    public QueryResponse execute(String sql, int maxRows) {
        validate(sql);

        String limitedSql = applyLimit(sql, maxRows);

        long start = System.currentTimeMillis();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(limitedSql);
        long elapsed = System.currentTimeMillis() - start;

        List<String> columns;
        if (!rows.isEmpty()) {
            columns = new ArrayList<>(rows.get(0).keySet());
        } else {
            columns = extractColumnNames(sql);
        }

        log.info("SQL query done: rows={}, time={}ms", rows.size(), elapsed);

        return QueryResponse.builder()
                .columns(columns)
                .rows(rows)
                .rowCount(rows.size())
                .executionTimeMs(elapsed)
                .build();
    }

    /**
     * 安全校验。
     */
    void validate(String sql) {
        if (sql == null || sql.isBlank()) {
            throw new IllegalArgumentException("SQL 不能为空");
        }
        if (sql.length() > 10000) {
            throw new IllegalArgumentException("SQL 长度超过限制 (10000 字符)");
        }
        if (!ALLOWED_START.matcher(sql).matches()) {
            throw new IllegalArgumentException("只允许 SELECT 查询语句");
        }
        if (DANGEROUS.matcher(sql).find()) {
            throw new IllegalArgumentException("SQL 包含禁止的关键词 (INSERT/UPDATE/DELETE/DROP 等)");
        }

        String stripped = stripStringLiterals(sql);

        if (SEMICOLON.matcher(stripped).find()) {
            throw new IllegalArgumentException("不允许执行多条 SQL 语句");
        }
        if (COMMENT.matcher(stripped).find()) {
            throw new IllegalArgumentException("SQL 不允许包含注释");
        }
    }

    /**
     * 追加 LIMIT（兼容 SQLite 和 PostgreSQL）。
     */
    private String applyLimit(String sql, int maxRows) {
        String upper = sql.toUpperCase(Locale.ENGLISH);
        if (upper.contains("LIMIT") || upper.contains("FETCH FIRST")) {
            return sql.trim();
        }
        String trimmed = sql.trim();
        if (trimmed.endsWith(";")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed + " LIMIT " + maxRows;
    }

    /**
     * 去除字符串常量，避免误判字符串内的分号或关键词。
     */

    private static final char SINGLE_QUOTE = '\'';
    private static final char DOUBLE_QUOTE = '"';
    private static final char BACKSLASH = '\\';

    private String stripStringLiterals(String sql) {
        StringBuilder sb = new StringBuilder();
        boolean inSingle = false;
        boolean inDouble = false;
        for (int i = 0; i < sql.length(); i++) {
            char c = sql.charAt(i);
            if (!inSingle && !inDouble) {
                if (c == SINGLE_QUOTE) { inSingle = true; }
                else if (c == DOUBLE_QUOTE) { inDouble = true; }
                else { sb.append(c); }
            } else if (inSingle) {
                if (c == BACKSLASH && i + 1 < sql.length()) { i++; }
                else if (c == SINGLE_QUOTE) { inSingle = false; }
            } else {
                if (c == BACKSLASH && i + 1 < sql.length()) { i++; }
                else if (c == DOUBLE_QUOTE) { inDouble = false; }
            }
        }
        return sb.toString();
    }

    /**
     * 从 SQL 中提取列名（空结果时的降级方案）。
     */
    private List<String> extractColumnNames(String sql) {
        List<String> columns = new ArrayList<>();
        String upper = sql.toUpperCase(Locale.ENGLISH).trim();
        int fromIdx = upper.indexOf(" FROM ");
        if (fromIdx <= 0) return columns;

        String selectPart = sql.substring(6, fromIdx).trim();
        if ("*".equals(selectPart)) return columns;

        for (String part : selectPart.split(",")) {
            part = part.trim();
            int asIdx = part.toUpperCase(Locale.ENGLISH).lastIndexOf(" AS ");
            if (asIdx > 0) {
                columns.add(part.substring(asIdx + 4).trim());
            } else {
                int dotIdx = part.lastIndexOf('.');
                String col = dotIdx > 0 ? part.substring(dotIdx + 1).trim() : part.trim();
                columns.add(col);
            }
        }
        return columns;
    }
}

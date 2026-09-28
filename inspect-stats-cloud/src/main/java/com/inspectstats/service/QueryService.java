package com.inspectstats.service;

import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.ColumnMapRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.inspectstats.common.Texts;
import com.inspectstats.dto.QueryResponse;

/**
 * Custom SQL query service — security validation + execution.
 *
 * <p>Security rules:</p>
 * <ul>
 *   <li>Only SELECT and WITH (CTE) allowed</li>
 *   <li>No multi-statement (semicolon)</li>
 *   <li>No dangerous keywords</li>
 *   <li>No comment bypass</li>
 *   <li>Row count limit</li>
 * </ul>
 */
@Service
public class QueryService {
    private static final Logger log = LoggerFactory.getLogger(QueryService.class);

    /** Must start with SELECT or WITH */
    private static final Pattern ALLOWED_START =
            Pattern.compile("^\\s*(SELECT|WITH)\\s+.*", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    /** Forbidden keywords */
    private static final Pattern DANGEROUS = Pattern.compile(
            "\\b(INSERT|UPDATE|DELETE|DROP|TRUNCATE|ALTER|CREATE|GRANT|REVOKE|REPLACE|MERGE|EXEC(UTE)?|CALL)\\b",
            Pattern.CASE_INSENSITIVE);

    /** Detect comments */
    private static final Pattern COMMENT = Pattern.compile("--|/\\*|\\*/");

    /** Detect semicolons */
    private static final Pattern SEMICOLON = Pattern.compile(";");

    private final JdbcTemplate jdbcTemplate;

    /**
     * 构造查询服务。
     *
     * @param jdbcTemplate 实际执行 SQL 的模板；单元测试里只验证 {@link #validate} 时可传 {@code null}
     */
    public QueryService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Execute SQL query.
     *
     * <p>The statement is validated by {@link #validate(String)} before it reaches the
     * driver, and the row count is capped through {@code PreparedStatement.setMaxRows}
     * so that no dialect-specific LIMIT clause is needed.</p>
     *
     * @param sql     SQL statement; must be a single SELECT / WITH statement
     * @param maxRows max row count returned to the caller
     * @return query result (columns + rows + count + elapsed)
     * @throws IllegalArgumentException when the statement is empty or violates any of the
     *         security rules listed on this class
     */
    @SuppressWarnings("DataFlowIssue")
    public QueryResponse execute(String sql, int maxRows) {
        validate(sql);
        long start = System.currentTimeMillis();
        ColumnMapRowMapper rowMapper = new ColumnMapRowMapper();
        List<Map<String, Object>> rows = jdbcTemplate.query(
                sql,
                // 原实现为 ps.setInt(1, maxRows)，但 SQL 中并不存在 ? 占位符，
                // 在 SQLite 下会直接抛 "parameter index out of range"；
                // setMaxRows 由 JDBC 驱动层生效，不要求 SQL 含占位符。
                (PreparedStatement ps) -> ps.setMaxRows(maxRows),
                rowMapper);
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
     * Security validation.
     *
     * @param sql raw SQL from the request; null/blank is rejected
     * @throws IllegalArgumentException when the statement is empty or violates any rule
     */
    void validate(String sql) {
        if (Texts.trimmed(sql).isEmpty()) {
            throw new IllegalArgumentException("SQL must not be empty");
        }
        if (sql.length() > 10000) {
            throw new IllegalArgumentException("SQL exceeds max length (10,000 chars)");
        }
        if (!ALLOWED_START.matcher(sql).matches()) {
            throw new IllegalArgumentException("Only SELECT queries are allowed");
        }
        if (DANGEROUS.matcher(sql).find()) {
            throw new IllegalArgumentException("SQL contains forbidden keywords (INSERT/UPDATE/DELETE/DROP etc.)");
        }

        String stripped = stripStringLiterals(sql);

        if (SEMICOLON.matcher(stripped).find()) {
            throw new IllegalArgumentException("Multiple SQL statements are not allowed");
        }
        if (COMMENT.matcher(stripped).find()) {
            throw new IllegalArgumentException("SQL comments are not allowed");
        }
    }

    /**
     * Strip string literals to avoid false positives on semicolons/keywords inside strings.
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
                if (c == SINGLE_QUOTE) {
                    inSingle = true;
                } else if (c == DOUBLE_QUOTE) {
                    inDouble = true;
                } else {
                    sb.append(c);
                }
            } else if (inSingle) {
                if (c == BACKSLASH && i + 1 < sql.length()) {
                    i++;
                } else if (c == SINGLE_QUOTE) {
                    inSingle = false;
                } else {
                    // 单引号字符串内部的普通字符：本方法的目的就是剥掉字符串内容，
                    // 这里刻意不处理。写出 else 是为了让「有这个分支」而不是「漏了」
                    // 一眼可见 —— 状态机的空分支最容易被误读成遗漏。
                }
            } else {
                if (c == BACKSLASH && i + 1 < sql.length()) {
                    i++;
                } else if (c == DOUBLE_QUOTE) {
                    inDouble = false;
                } else {
                    // 双引号字符串内部的普通字符：同上，刻意不处理
                }
            }
        }
        return sb.toString();
    }

    /**
     * 从 SQL 文本里粗略提取列名，用于结果集为空时仍能给出表头。
     *
     * <p>只做字符串解析，不解析 SQL 语法：取 {@code FROM} 之前的投影部分，
     * 有 {@code AS} 取别名，否则取最后一个点号之后的名字。解析不出时返回空列表，
     * 由调用方决定展示什么 —— 这里不抛异常，表头缺失不该让查询失败。</p>
     *
     * @param sql 已通过安全校验的查询语句
     * @return 列名列表；无法解析时为空的列表（不是 null）
     */
    private List<String> extractColumnNames(String sql) {
        List<String> columns = new ArrayList<>();
        String upper = sql.toUpperCase(Locale.ENGLISH).trim();
        int fromIdx = upper.indexOf(" FROM ");
        if (fromIdx <= 0) {
            return columns;
        }

        String selectPart = sql.substring(6, fromIdx).trim();
        if ("*".equals(selectPart)) {
            return columns;
        }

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

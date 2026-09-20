package com.inspectstats.service;

import com.inspectstats.dto.QueryResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * QueryService 安全校验测试。
 */
class QueryServiceTest {

    private QueryService service;

    @BeforeEach
    void setUp() {
        // JdbcTemplate 不会在 validate 阶段被调用，传 null 即可
        service = new QueryService(null);
    }

    @Test
    @DisplayName("合法 SELECT — 通过")
    void shouldAcceptValidSelect() {
        assertDoesNotThrow(() ->
                service.validate("SELECT * FROM inspect_generation_records"));
    }

    @Test
    @DisplayName("合法 WITH CTE — 通过")
    void shouldAcceptWithCte() {
        assertDoesNotThrow(() ->
                service.validate("WITH t AS (SELECT 1) SELECT * FROM t"));
    }

    @Test
    @DisplayName("合法 SELECT 含 WHERE/JOIN/GROUP BY")
    void shouldAcceptComplexSelect() {
        assertDoesNotThrow(() ->
                service.validate("SELECT user_id, COUNT(*) AS cnt FROM inspect_generation_records WHERE generated_at > '2026-01-01' GROUP BY user_id ORDER BY cnt DESC"));
    }

    @Test
    @DisplayName("合法 SELECT 含字符串字面量")
    void shouldAcceptStringLiterals() {
        assertDoesNotThrow(() ->
                service.validate("SELECT * FROM users WHERE user_name = '张三' AND team = 'DBA团队'"));
    }

    @Test
    @DisplayName("拒绝 INSERT")
    void shouldRejectInsert() {
        assertThrows(IllegalArgumentException.class, () ->
                service.validate("INSERT INTO users VALUES (1, 'test')"));
    }

    @Test
    @DisplayName("拒绝 UPDATE")
    void shouldRejectUpdate() {
        assertThrows(IllegalArgumentException.class, () ->
                service.validate("UPDATE users SET user_name = 'hack' WHERE id = 1"));
    }

    @Test
    @DisplayName("拒绝 DELETE")
    void shouldRejectDelete() {
        assertThrows(IllegalArgumentException.class, () ->
                service.validate("DELETE FROM users WHERE id = 1"));
    }

    @Test
    @DisplayName("拒绝 DROP")
    void shouldRejectDrop() {
        assertThrows(IllegalArgumentException.class, () ->
                service.validate("DROP TABLE users"));
    }

    @Test
    @DisplayName("拒绝 TRUNCATE")
    void shouldRejectTruncate() {
        assertThrows(IllegalArgumentException.class, () ->
                service.validate("TRUNCATE TABLE users"));
    }

    @Test
    @DisplayName("拒绝 ALTER")
    void shouldRejectAlter() {
        assertThrows(IllegalArgumentException.class, () ->
                service.validate("ALTER TABLE users ADD COLUMN hacked TEXT"));
    }

    @Test
    @DisplayName("拒绝多语句（分号）")
    void shouldRejectMultipleStatements() {
        assertThrows(IllegalArgumentException.class, () ->
                service.validate("SELECT 1; DROP TABLE users;"));
    }

    @Test
    @DisplayName("拒绝注释绕过")
    void shouldRejectComments() {
        assertThrows(IllegalArgumentException.class, () ->
                service.validate("SELECT 1 -- comment"));
        assertThrows(IllegalArgumentException.class, () ->
                service.validate("SELECT /* inline */ 1"));
    }

    @Test
    @DisplayName("拒绝空 SQL")
    void shouldRejectEmpty() {
        assertThrows(IllegalArgumentException.class, () ->
                service.validate(""));
        assertThrows(IllegalArgumentException.class, () ->
                service.validate(null));
    }

    @Test
    @DisplayName("拒绝非 SELECT 开头")
    void shouldRejectNonSelect() {
        assertThrows(IllegalArgumentException.class, () ->
                service.validate("SHOW TABLES"));
        assertThrows(IllegalArgumentException.class, () ->
                service.validate("DESCRIBE users"));
    }

    @Test
    @DisplayName("拒绝 CREATE")
    void shouldRejectCreate() {
        assertThrows(IllegalArgumentException.class, () ->
                service.validate("CREATE TABLE hack (id INT)"));
    }

    @Test
    @DisplayName("行数上限 — 超过 maxRows 时结果被截断")
    void shouldApplyMaxRows() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(
                new DriverManagerDataSource("jdbc:sqlite::memory:"));
        QueryService queryService = new QueryService(jdbcTemplate);

        QueryResponse response = queryService.execute(
                "SELECT 1 AS n UNION ALL SELECT 2 UNION ALL SELECT 3", 2);

        assertEquals(2, response.getRowCount());
        assertEquals(2, response.getRows().size());
    }

    @Test
    @DisplayName("行数上限 — 结果不足 maxRows 时全量返回")
    void shouldReturnAllRowsWhenUnderLimit() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(
                new DriverManagerDataSource("jdbc:sqlite::memory:"));
        QueryService queryService = new QueryService(jdbcTemplate);

        QueryResponse response = queryService.execute(
                "SELECT 1 AS n UNION ALL SELECT 2", 100);

        assertEquals(2, response.getRowCount());
    }
}

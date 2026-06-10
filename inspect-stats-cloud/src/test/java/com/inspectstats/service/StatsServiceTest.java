package com.inspectstats.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.cache.StatsQueryCache;
import com.inspectstats.dto.*;
import com.inspectstats.mapper.InspectGenerationRecordMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * StatsService 全方法单元测试。
 */
@ExtendWith(MockitoExtension.class)
class StatsServiceTest {

    @Mock private InspectGenerationRecordMapper recordMapper;
    @Mock private StatsQueryCache queryCache;

    private StatsService service;

    @BeforeEach
    void setUp() {
        service = new StatsService(recordMapper, queryCache, new ObjectMapper());
    }

    // ================================================================
    // summary
    // ================================================================
    @Nested
    @DisplayName("summary()")
    class Summary {

        @Test
        @DisplayName("默认30天 — 正常返回")
        void shouldReturnSummaryWithDefaults() {
            Map<String, Object> row = mapOf("cnt", 7349L, "total_lines", 286611L);
            when(recordMapper.totalStats(anyString(), anyString())).thenReturn(List.of(row));
            when(recordMapper.countByCategory(anyString(), anyString())).thenReturn(List.of(
                    mapOf("category", "infrastructure", "cnt", 1820L),
                    mapOf("category", "application", "cnt", 1450L)));
            when(recordMapper.countDistinctUsers(anyString(), anyString())).thenReturn(20L);
            when(recordMapper.countDistinctTeams(anyString(), anyString())).thenReturn(6L);
            when(recordMapper.countDistinctDepartments(anyString(), anyString())).thenReturn(4L);
            when(recordMapper.countDistinctPdus(anyString(), anyString())).thenReturn(4L);
            when(recordMapper.countDistinctOmrp(anyString(), anyString())).thenReturn(8L);

            StatsSummaryResponse resp = service.summary(null, null, null);

            assertEquals(7349L, resp.getTotalGenerations());
            assertEquals(286611L, resp.getTotalCodeLines());
            assertEquals(20L, resp.getActiveUsers());
            assertEquals(2, resp.getCoverage().size());
            assertNotNull(resp.getPeriod());
            verify(recordMapper).totalStats(anyString(), anyString());
        }

        @Test
        @DisplayName("空数据 — 全部归零")
        void shouldReturnZeroForEmpty() {
            when(recordMapper.totalStats(anyString(), anyString())).thenReturn(List.of());
            when(recordMapper.countByCategory(anyString(), anyString())).thenReturn(List.of());
            when(recordMapper.countDistinctUsers(anyString(), anyString())).thenReturn(0L);
            when(recordMapper.countDistinctTeams(anyString(), anyString())).thenReturn(0L);
            when(recordMapper.countDistinctDepartments(anyString(), anyString())).thenReturn(0L);
            when(recordMapper.countDistinctPdus(anyString(), anyString())).thenReturn(0L);
            when(recordMapper.countDistinctOmrp(anyString(), anyString())).thenReturn(0L);

            StatsSummaryResponse resp = service.summary(null, null, null);

            assertEquals(0L, resp.getTotalGenerations());
            assertEquals(0.0, resp.getAvgCodeLines());
            assertTrue(resp.getCoverage().isEmpty());
        }
    }

    // ================================================================
    // byUser
    // ================================================================
    @Nested
    @DisplayName("byUser()")
    class ByUser {

        @Test
        @DisplayName("Top 5 排名 — 含常用类型")
        void shouldReturnUserRanking() {
            when(recordMapper.rankingByUser(anyString(), anyString())).thenReturn(List.of(
                    mapOf("user_id", "zhang.san", "user_name", "张三", "team", "基础运维组",
                          "cnt", 420L, "last_at", "2026-06-09T18:30:00"),
                    mapOf("user_id", "li.si", "user_name", "李四", "team", "应用运维组",
                          "cnt", 385L, "last_at", "2026-06-09T17:15:00")));
            when(recordMapper.favoriteTypeByUser("zhang.san")).thenReturn(List.of(
                    mapOf("inspect_type", "disk_usage", "cnt", 120L)));
            when(recordMapper.favoriteTypeByUser("li.si")).thenReturn(List.of(
                    mapOf("inspect_type", "http_status", "cnt", 95L)));

            UserStatsResponse resp = service.byUser(null, null, null, 5);

            assertEquals(2, resp.getRanking().size());
            assertEquals(1, resp.getRanking().get(0).getRank());
            assertEquals("zhang.san", resp.getRanking().get(0).getUserId());
            assertEquals("张三", resp.getRanking().get(0).getUserName());
            assertEquals("基础运维组", resp.getRanking().get(0).getTeam());
            assertEquals("disk_usage", resp.getRanking().get(0).getFavoriteType());
        }

        @Test
        @DisplayName("空排名 — 返回空列表")
        void shouldReturnEmptyRanking() {
            when(recordMapper.rankingByUser(anyString(), anyString())).thenReturn(List.of());
            UserStatsResponse resp = service.byUser(null, null, null, 10);
            assertTrue(resp.getRanking().isEmpty());
        }
    }

    // ================================================================
    // byType
    // ================================================================
    @Nested
    @DisplayName("byType()")
    class ByType {

        @Test
        @DisplayName("类型分布 — 按 count 降序")
        void shouldReturnTypeStats() {
            when(recordMapper.statsByType(anyString(), anyString())).thenReturn(List.of(
                    mapOf("inspect_type", "disk_usage", "category", "infrastructure",
                          "cnt", 520L, "user_cnt", 18L),
                    mapOf("inspect_type", "http_status", "category", "application",
                          "cnt", 480L, "user_cnt", 16L)));

            TypeStatsResponse resp = service.byType(null, null);

            assertEquals(2, resp.getTypes().size());
            assertEquals("disk_usage", resp.getTypes().get(0).getType());
            assertEquals(520L, resp.getTypes().get(0).getCount());
            assertEquals(18L, resp.getTypes().get(0).getUserCount());
            assertTrue(resp.getTypes().get(0).getAvgPerUser() > 0);
        }
    }

    // ================================================================
    // byOmrp
    // ================================================================
    @Nested
    @DisplayName("byOmrp()")
    class ByOmrp {

        @Test
        @DisplayName("Top 3 OMRP")
        void shouldReturnOmrpStats() {
            when(recordMapper.statsByOmrp(anyString(), anyString())).thenReturn(List.of(
                    mapOf("omrp_address", "http://10.0.1.50:8080", "cnt", 1200L,
                          "total_lines", 46800L, "user_cnt", 18L,
                          "last_at", "2026-06-09T18:30:00"),
                    mapOf("omrp_address", "http://10.0.2.50:8080", "cnt", 1150L,
                          "total_lines", 45000L, "user_cnt", 17L,
                          "last_at", "2026-06-09T17:45:00"),
                    mapOf("omrp_address", "http://10.0.3.50:8080", "cnt", 1100L,
                          "total_lines", 43000L, "user_cnt", 16L,
                          "last_at", "2026-06-09T17:00:00")));

            OmrpStatsResponse resp = service.byOmrp(null, null, 3);

            assertEquals(3, resp.getOmrpStats().size());
            assertEquals("http://10.0.1.50:8080", resp.getOmrpStats().get(0).getOmrpAddress());
            assertEquals(1200L, resp.getOmrpStats().get(0).getGenerationCount());
        }

        @Test
        @DisplayName("TopN 截断")
        void shouldTruncateToTopN() {
            when(recordMapper.statsByOmrp(anyString(), anyString())).thenReturn(List.of(
                    mapOf("omrp_address", "a", "cnt", 100L, "total_lines", 4000L, "user_cnt", 5L, "last_at", "x"),
                    mapOf("omrp_address", "b", "cnt", 90L, "total_lines", 3600L, "user_cnt", 4L, "last_at", "x"),
                    mapOf("omrp_address", "c", "cnt", 80L, "total_lines", 3200L, "user_cnt", 3L, "last_at", "x")));

            OmrpStatsResponse resp = service.byOmrp(null, null, 2);
            assertEquals(2, resp.getOmrpStats().size());
        }
    }

    // ================================================================
    // byDepartment / byPdu / byResponsibility / byTeam
    // ================================================================
    @Nested
    @DisplayName("byDepartment / byPdu / byTeam / byResponsibility")
    class OrgStats {

        @Test
        @DisplayName("部门统计 — 4个部门")
        void shouldReturnDepartmentStats() {
            when(recordMapper.statsByDepartment(anyString(), anyString())).thenReturn(List.of(
                    mapOf("name", "平台研发部", "cnt", 3200L, "total_lines", 124800L,
                          "user_cnt", 12L, "last_at", "2026-06-09T18:30:00")));

            List<OrgStatsItem> resp = service.byDepartment(null, null);
            assertEquals(1, resp.size());
            assertEquals("平台研发部", resp.get(0).getName());
            assertEquals(3200L, resp.get(0).getGenerationCount());
        }

        @Test
        @DisplayName("PDU 统计")
        void shouldReturnPduStats() {
            when(recordMapper.statsByPdu(anyString(), anyString())).thenReturn(List.of(
                    mapOf("name", "PDU-基础平台", "cnt", 4200L, "total_lines", 163800L,
                          "user_cnt", 13L, "last_at", "2026-06-09T18:30:00")));

            List<OrgStatsItem> resp = service.byPdu(null, null);
            assertEquals(1, resp.size());
            assertEquals("PDU-基础平台", resp.get(0).getName());
        }

        @Test
        @DisplayName("团队统计")
        void shouldReturnTeamStats() {
            when(recordMapper.statsByTeam(anyString(), anyString())).thenReturn(List.of(
                    mapOf("name", "基础运维组", "cnt", 1800L, "total_lines", 70200L,
                          "user_cnt", 5L, "last_at", "2026-06-09T18:30:00")));

            List<OrgStatsItem> resp = service.byTeam(null, null);
            assertEquals(1, resp.size());
            assertEquals("基础运维组", resp.get(0).getName());
        }

        @Test
        @DisplayName("责任田统计")
        void shouldReturnResponsibilityStats() {
            when(recordMapper.statsByResponsibility(anyString(), anyString())).thenReturn(List.of(
                    mapOf("name", "张三", "cnt", 500L, "total_lines", 19500L,
                          "user_cnt", 1L, "last_at", "2026-06-09T18:00:00")));

            List<OrgStatsItem> resp = service.byResponsibility(null, null);
            assertEquals(1, resp.size());
            assertEquals("张三", resp.get(0).getName());
            assertEquals(500L, resp.get(0).getGenerationCount());
        }
    }

    // ================================================================
    // trend
    // ================================================================
    @Nested
    @DisplayName("trend()")
    class Trend {

        @Test
        @DisplayName("30天趋势")
        void shouldReturnTrend() {
            List<Map<String, Object>> rows = new ArrayList<>();
            for (int i = 1; i <= 30; i++) {
                rows.add(mapOf("dt", "2026-05-" + String.format("%02d", i),
                               "cnt", 200L + i * 10L, "user_cnt", 15L + (i % 5)));
            }
            when(recordMapper.trendByDay(anyString(), anyString())).thenReturn(rows);

            TrendResponse resp = service.trend("day", null, null, null);

            assertEquals("day", resp.getGranularity());
            assertEquals(30, resp.getPoints().size());
            assertEquals("2026-05-01", resp.getPoints().get(0).getDate());
        }
    }

    // ================================================================
    // detail
    // ================================================================
    @Nested
    @DisplayName("detail()")
    class Detail {

        @Test
        @DisplayName("正常分页")
        void shouldReturnDetailPaginated() {
            var record = com.inspectstats.entity.InspectGenerationRecord.builder()
                    .trackId("trk-20260609-a1b2c3d4").inspectId("insp-abc")
                    .requestId("req-001").userId("zhang.san").userName("张三")
                    .team("基础运维组").department("平台研发部").pdu("PDU-基础平台")
                    .inspectType("disk_usage").inspectTarget("web-server-01")
                    .category("infrastructure").omrpAddress("http://10.0.1.50:8080")
                    .responsibilityArea("zhang.san").codeLines(85)
                    .generatedAt(java.time.LocalDateTime.of(2026, 6, 9, 18, 30))
                    .sourceIp("10.53.68.68").hostname("ops-bj-04").build();

            when(recordMapper.detailQuery(anyString(), anyString(), any(), any(), any(), any()))
                    .thenReturn(List.of(record));

            var resp = service.detail(null, null, null, null, null, null, 1, 20);

            assertEquals(1L, resp.getTotal());
            assertEquals(1, resp.getRecords().size());
            assertEquals("trk-20260609-a1b2c3d4", resp.getRecords().get(0).getTrackId());
            assertEquals("zhang.san", resp.getRecords().get(0).getUserId());
        }

        @Test
        @DisplayName("空结果")
        void shouldReturnEmptyDetail() {
            when(recordMapper.detailQuery(anyString(), anyString(), any(), any(), any(), any()))
                    .thenReturn(List.of());

            var resp = service.detail(null, null, null, null, null, null, 1, 20);

            assertEquals(0L, resp.getTotal());
            assertTrue(resp.getRecords().isEmpty());
        }
    }

    // ---- 辅助 ----
    /**
     * 可变参数构造 LinkedHashMap，保持插入顺序。
     * 用法: mapOf("key1", val1, "key2", val2, ...)
     */
    private Map<String, Object> mapOf(Object... keyValues) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException("参数必须成对出现 (key, value)");
        }
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            m.put((String) keyValues[i], keyValues[i + 1]);
        }
        return m;
    }
}

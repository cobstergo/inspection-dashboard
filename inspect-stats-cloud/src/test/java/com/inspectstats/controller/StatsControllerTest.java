package com.inspectstats.controller;

import com.inspectstats.common.PageResult;
import com.inspectstats.dto.*;
import com.inspectstats.service.StatsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * StatsController 全接口单元测试。
 * 使用与 data-demo.sql 一致的 mock 数据。
 */
@WebMvcTest(StatsController.class)
class StatsControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private StatsService statsService;

    // ================================================================
    // GET /api/v1/stats/summary
    // ================================================================
    @Nested
    @DisplayName("GET /api/v1/stats/summary")
    class SummaryTests {

        @Test
        @DisplayName("正常返回 — 默认30天统计")
        void shouldReturnSummaryWithDefaults() throws Exception {
            when(statsService.summary(any(), any(), any()))
                    .thenReturn(StatsSummaryResponse.builder()
                            .period(StatsSummaryResponse.PeriodInfo.builder()
                                    .start("2026-05-10").end("2026-06-09").build())
                            .totalGenerations(7349L)
                            .totalCodeLines(286611L)
                            .avgCodeLines(39.0)
                            .activeUsers(20L)
                            .activeTeams(6L)
                            .activeDepartments(4L)
                            .activePdus(4L)
                            .activeClients(3L)
                            .activeOmrpInstances(8L)
                            .responsibilityAreasCount(20L)
                            .inspectTypesCount(20L)
                            .coverage(Map.of(
                                    "infrastructure", 1820L,
                                    "application", 1450L,
                                    "database", 1100L,
                                    "middleware", 980L,
                                    "network", 1200L,
                                    "security", 799L))
                            .build());

            mockMvc.perform(get("/api/v1/stats/summary"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.total_generations").value(7349))
                    .andExpect(jsonPath("$.data.total_code_lines").value(286611))
                    .andExpect(jsonPath("$.data.avg_code_lines").value(39.0))
                    .andExpect(jsonPath("$.data.active_users").value(20))
                    .andExpect(jsonPath("$.data.active_teams").value(6))
                    .andExpect(jsonPath("$.data.active_departments").value(4))
                    .andExpect(jsonPath("$.data.active_pdus").value(4))
                    .andExpect(jsonPath("$.data.active_omrp_instances").value(8))
                    .andExpect(jsonPath("$.data.coverage.infrastructure").value(1820))
                    .andExpect(jsonPath("$.data.period.start").value("2026-05-10"))
                    .andExpect(jsonPath("$.data.period.end").value("2026-06-09"));
        }

        @Test
        @DisplayName("指定日期范围")
        void shouldReturnSummaryWithDateRange() throws Exception {
            when(statsService.summary(eq("2026-06-01"), eq("2026-06-09"), any()))
                    .thenReturn(StatsSummaryResponse.builder()
                            .totalGenerations(1200L).totalCodeLines(48000L).avgCodeLines(40.0)
                            .activeUsers(18L).activeTeams(5L).activeDepartments(4L)
                            .activePdus(4L).activeOmrpInstances(8L)
                            .coverage(Map.of("infrastructure", 350L, "application", 280L))
                            .build());

            mockMvc.perform(get("/api/v1/stats/summary")
                            .param("start_date", "2026-06-01")
                            .param("end_date", "2026-06-09"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total_generations").value(1200));
        }

        @Test
        @DisplayName("空数据 — 新系统无记录")
        void shouldReturnZeroForEmptyData() throws Exception {
            when(statsService.summary(any(), any(), any()))
                    .thenReturn(StatsSummaryResponse.builder()
                            .totalGenerations(0L).totalCodeLines(0L).avgCodeLines(0.0)
                            .activeUsers(0L).activeTeams(0L).activeDepartments(0L)
                            .activePdus(0L).activeOmrpInstances(0L)
                            .coverage(Map.of()).build());

            mockMvc.perform(get("/api/v1/stats/summary"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.total_generations").value(0));
        }
    }

    // ================================================================
    // GET /api/v1/stats/by-user
    // ================================================================
    @Nested
    @DisplayName("GET /api/v1/stats/by-user")
    class ByUserTests {

        @Test
        @DisplayName("正常返回 — Top 10 用户排名")
        void shouldReturnUserRanking() throws Exception {
            when(statsService.byUser(any(), any(), any(), eq(10)))
                    .thenReturn(UserStatsResponse.builder()
                            .ranking(List.of(
                                    UserStatsResponse.UserRankItem.builder()
                                            .rank(1).userId("zhang.san").userName("张三")
                                            .team("基础运维组").count(420L)
                                            .lastGeneratedAt("2026-06-09T18:30:00")
                                            .favoriteType("disk_usage").build(),
                                    UserStatsResponse.UserRankItem.builder()
                                            .rank(2).userId("li.si").userName("李四")
                                            .team("应用运维组").count(385L)
                                            .lastGeneratedAt("2026-06-09T17:15:00")
                                            .favoriteType("http_status").build(),
                                    UserStatsResponse.UserRankItem.builder()
                                            .rank(3).userId("wang.wu").userName("王五")
                                            .team("基础运维组").count(360L)
                                            .lastGeneratedAt("2026-06-09T16:45:00")
                                            .favoriteType("cpu_load").build()
                            )).build());

            mockMvc.perform(get("/api/v1/stats/by-user").param("top_n", "10"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.ranking[0].user_id").value("zhang.san"))
                    .andExpect(jsonPath("$.data.ranking[0].user_name").value("张三"))
                    .andExpect(jsonPath("$.data.ranking[0].team").value("基础运维组"))
                    .andExpect(jsonPath("$.data.ranking[0].count").value(420))
                    .andExpect(jsonPath("$.data.ranking[0].favorite_type").value("disk_usage"))
                    .andExpect(jsonPath("$.data.ranking.length()").value(3));
        }

        @Test
        @DisplayName("指定团队筛选")
        void shouldFilterByTeam() throws Exception {
            when(statsService.byUser(any(), any(), eq("DBA团队"), anyInt()))
                    .thenReturn(UserStatsResponse.builder()
                            .ranking(List.of(UserStatsResponse.UserRankItem.builder()
                                    .rank(1).userId("zhao.liu").userName("赵六")
                                    .team("DBA团队").count(180L)
                                    .favoriteType("db_connection").build()))
                            .build());

            mockMvc.perform(get("/api/v1/stats/by-user")
                            .param("team", "DBA团队").param("top_n", "5"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.ranking[0].team").value("DBA团队"));
        }
    }

    // ================================================================
    // GET /api/v1/stats/by-type
    // ================================================================
    @Nested
    @DisplayName("GET /api/v1/stats/by-type")
    class ByTypeTests {

        @Test
        @DisplayName("正常返回 — 类型分布")
        void shouldReturnTypeStats() throws Exception {
            when(statsService.byType(any(), any()))
                    .thenReturn(TypeStatsResponse.builder()
                            .types(List.of(
                                    TypeStatsResponse.TypeStatItem.builder()
                                            .type("disk_usage").category("infrastructure")
                                            .count(520L).userCount(18L).avgPerUser(28.9).build(),
                                    TypeStatsResponse.TypeStatItem.builder()
                                            .type("http_status").category("application")
                                            .count(480L).userCount(16L).avgPerUser(30.0).build(),
                                    TypeStatsResponse.TypeStatItem.builder()
                                            .type("db_connection").category("database")
                                            .count(350L).userCount(8L).avgPerUser(43.8).build()
                            )).build());

            mockMvc.perform(get("/api/v1/stats/by-type"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.types[0].type").value("disk_usage"))
                    .andExpect(jsonPath("$.data.types[0].category").value("infrastructure"))
                    .andExpect(jsonPath("$.data.types[0].count").value(520))
                    .andExpect(jsonPath("$.data.types[0].user_count").value(18))
                    .andExpect(jsonPath("$.data.types.length()").value(3));
        }
    }

    // ================================================================
    // GET /api/v1/stats/by-omrp
    // ================================================================
    @Nested
    @DisplayName("GET /api/v1/stats/by-omrp")
    class ByOmrpTests {

        @Test
        @DisplayName("正常返回 — Top 5 OMRP 统计")
        void shouldReturnOmrpStats() throws Exception {
            when(statsService.byOmrp(any(), any(), eq(5)))
                    .thenReturn(OmrpStatsResponse.builder()
                            .omrpStats(List.of(
                                    OmrpStatsResponse.OmrpStatItem.builder()
                                            .omrpAddress("http://10.0.1.50:8080")
                                            .generationCount(1200L).totalCodeLines(46800L)
                                            .avgCodeLines(39.0).activeUsers(18L)
                                            .lastGeneratedAt("2026-06-09T18:30:00").build(),
                                    OmrpStatsResponse.OmrpStatItem.builder()
                                            .omrpAddress("http://10.0.2.50:8080")
                                            .generationCount(1150L).totalCodeLines(45000L)
                                            .avgCodeLines(39.1).activeUsers(17L)
                                            .lastGeneratedAt("2026-06-09T17:45:00").build()
                            )).build());

            mockMvc.perform(get("/api/v1/stats/by-omrp").param("top_n", "5"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.omrp_stats[0].omrp_address").value("http://10.0.1.50:8080"))
                    .andExpect(jsonPath("$.data.omrp_stats[0].generation_count").value(1200))
                    .andExpect(jsonPath("$.data.omrp_stats[0].avg_code_lines").value(39.0))
                    .andExpect(jsonPath("$.data.omrp_stats[0].active_users").value(18));
        }
    }

    // ================================================================
    // GET /api/v1/stats/by-department
    // ================================================================
    @Nested
    @DisplayName("GET /api/v1/stats/by-department")
    class ByDepartmentTests {

        @Test
        @DisplayName("正常返回 — 部门统计")
        void shouldReturnDepartmentStats() throws Exception {
            when(statsService.byDepartment(any(), any()))
                    .thenReturn(List.of(
                            OrgStatsItem.builder().name("平台研发部").generationCount(3200L)
                                    .totalCodeLines(124800L).avgCodeLines(39.0)
                                    .activeUsers(12L).lastGeneratedAt("2026-06-09T18:30:00").build(),
                            OrgStatsItem.builder().name("数据平台部").generationCount(1500L)
                                    .totalCodeLines(58500L).avgCodeLines(39.0)
                                    .activeUsers(3L).lastGeneratedAt("2026-06-09T17:45:00").build(),
                            OrgStatsItem.builder().name("业务研发部").generationCount(1400L)
                                    .totalCodeLines(54600L).avgCodeLines(39.0)
                                    .activeUsers(3L).lastGeneratedAt("2026-06-09T17:00:00").build(),
                            OrgStatsItem.builder().name("安全合规部").generationCount(1249L)
                                    .totalCodeLines(48711L).avgCodeLines(39.0)
                                    .activeUsers(2L).lastGeneratedAt("2026-06-09T16:30:00").build()
                    ));

            mockMvc.perform(get("/api/v1/stats/by-department"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].name").value("平台研发部"))
                    .andExpect(jsonPath("$.data[0].generation_count").value(3200))
                    .andExpect(jsonPath("$.data[0].total_code_lines").value(124800))
                    .andExpect(jsonPath("$.data[0].active_users").value(12))
                    .andExpect(jsonPath("$.data.length()").value(4));
        }
    }

    // ================================================================
    // GET /api/v1/stats/by-pdu
    // ================================================================
    @Nested
    @DisplayName("GET /api/v1/stats/by-pdu")
    class ByPduTests {

        @Test
        @DisplayName("正常返回 — PDU 统计")
        void shouldReturnPduStats() throws Exception {
            when(statsService.byPdu(any(), any()))
                    .thenReturn(List.of(
                            OrgStatsItem.builder().name("PDU-基础平台").generationCount(4200L)
                                    .totalCodeLines(163800L).avgCodeLines(39.0)
                                    .activeUsers(13L).build(),
                            OrgStatsItem.builder().name("PDU-数据服务").generationCount(1500L)
                                    .totalCodeLines(58500L).avgCodeLines(39.0)
                                    .activeUsers(3L).build(),
                            OrgStatsItem.builder().name("PDU-业务支撑").generationCount(900L)
                                    .totalCodeLines(35100L).avgCodeLines(39.0)
                                    .activeUsers(2L).build(),
                            OrgStatsItem.builder().name("PDU-安全").generationCount(749L)
                                    .totalCodeLines(29211L).avgCodeLines(39.0)
                                    .activeUsers(2L).build()
                    ));

            mockMvc.perform(get("/api/v1/stats/by-pdu"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].name").value("PDU-基础平台"))
                    .andExpect(jsonPath("$.data.length()").value(4));
        }
    }

    // ================================================================
    // GET /api/v1/stats/by-responsibility
    // ================================================================
    @Nested
    @DisplayName("GET /api/v1/stats/by-responsibility")
    class ByResponsibilityTests {

        @Test
        @DisplayName("正常返回 — 责任田统计 (Top 20)")
        void shouldReturnResponsibilityStats() throws Exception {
            List<OrgStatsItem> items = new ArrayList<>();
            String[] names = {"张三", "李四", "王五", "赵六", "孙七", "周八", "吴九", "郑十", "钱一", "陈二"};
            for (int i = 0; i < 10; i++) {
                items.add(OrgStatsItem.builder().name(names[i])
                        .generationCount(500L - i * 30).totalCodeLines(19500L - i * 1200)
                        .avgCodeLines(39.0).activeUsers(1L)
                        .lastGeneratedAt("2026-06-09T18:00:00").build());
            }
            when(statsService.byResponsibility(any(), any())).thenReturn(items);

            mockMvc.perform(get("/api/v1/stats/by-responsibility"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data[0].name").value("张三"))
                    .andExpect(jsonPath("$.data.length()").value(10));
        }
    }

    // ================================================================
    // GET /api/v1/stats/by-team
    // ================================================================
    @Nested
    @DisplayName("GET /api/v1/stats/by-team")
    class ByTeamTests {

        @Test
        @DisplayName("正常返回 — 6个团队统计")
        void shouldReturnTeamStats() throws Exception {
            when(statsService.byTeam(any(), any()))
                    .thenReturn(List.of(
                            OrgStatsItem.builder().name("基础运维组").generationCount(1800L)
                                    .totalCodeLines(70200L).avgCodeLines(39.0).activeUsers(5L).build(),
                            OrgStatsItem.builder().name("应用运维组").generationCount(1500L)
                                    .totalCodeLines(58500L).avgCodeLines(39.0).activeUsers(4L).build(),
                            OrgStatsItem.builder().name("DBA团队").generationCount(1100L)
                                    .totalCodeLines(42900L).avgCodeLines(39.0).activeUsers(3L).build(),
                            OrgStatsItem.builder().name("中间件团队").generationCount(1000L)
                                    .totalCodeLines(39000L).avgCodeLines(39.0).activeUsers(3L).build(),
                            OrgStatsItem.builder().name("安全团队").generationCount(949L)
                                    .totalCodeLines(37011L).avgCodeLines(39.0).activeUsers(3L).build(),
                            OrgStatsItem.builder().name("网络团队").generationCount(1000L)
                                    .totalCodeLines(39000L).avgCodeLines(39.0).activeUsers(2L).build()
                    ));

            mockMvc.perform(get("/api/v1/stats/by-team"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].name").value("基础运维组"))
                    .andExpect(jsonPath("$.data.length()").value(6));
        }
    }

    // ================================================================
    // GET /api/v1/stats/trend
    // ================================================================
    @Nested
    @DisplayName("GET /api/v1/stats/trend")
    class TrendTests {

        @Test
        @DisplayName("正常返回 — 30天趋势")
        void shouldReturnTrend() throws Exception {
            List<TrendResponse.TrendPoint> points = new ArrayList<>();
            for (int i = 30; i >= 1; i--) {
                points.add(TrendResponse.TrendPoint.builder()
                        .date(String.format("2026-%02d-%02d", 5, 10 + (i % 20)))
                        .count(200L + (i * 10)).uniqueUsers(15L + (i % 5)).build());
            }
            when(statsService.trend(eq("day"), any(), any(), any()))
                    .thenReturn(TrendResponse.builder().granularity("day").points(points).build());

            mockMvc.perform(get("/api/v1/stats/trend").param("granularity", "day"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.granularity").value("day"))
                    .andExpect(jsonPath("$.data.points.length()").value(30))
                    .andExpect(jsonPath("$.data.points[0].date").isString())
                    .andExpect(jsonPath("$.data.points[0].count").isNumber())
                    .andExpect(jsonPath("$.data.points[0].unique_users").isNumber());
        }

        @Test
        @DisplayName("按用户筛选趋势")
        void shouldReturnTrendForSpecificUser() throws Exception {
            when(statsService.trend(eq("day"), eq("zhang.san"), any(), any()))
                    .thenReturn(TrendResponse.builder().granularity("day")
                            .points(List.of(TrendResponse.TrendPoint.builder()
                                    .date("2026-06-01").count(15L).uniqueUsers(1L).build()))
                            .build());

            mockMvc.perform(get("/api/v1/stats/trend")
                            .param("granularity", "day")
                            .param("user_id", "zhang.san"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.points[0].unique_users").value(1));
        }
    }

    // ================================================================
    // GET /api/v1/stats/detail
    // ================================================================
    @Nested
    @DisplayName("GET /api/v1/stats/detail")
    class DetailTests {

        @Test
        @DisplayName("正常返回 — 分页明细")
        void shouldReturnDetailPaginated() throws Exception {
            List<DetailQueryResponse> records = List.of(
                    DetailQueryResponse.builder()
                            .trackId("trk-20260609-a1b2c3d4").inspectId("insp-abc123")
                            .userId("zhang.san").userName("张三")
                            .team("基础运维组").department("平台研发部").pdu("PDU-基础平台")
                            .inspectType("disk_usage").inspectTarget("web-server-01")
                            .category("infrastructure").omrpAddress("http://10.0.1.50:8080")
                            .responsibilityArea("zhang.san").codeLines(85)
                            .generatedAt("2026-06-09T18:30:00")
                            .sourceIp("10.53.68.68").hostname("ops-bj-04").build(),
                    DetailQueryResponse.builder()
                            .trackId("trk-20260609-e5f6g7h8").inspectId("insp-def456")
                            .userId("li.si").userName("李四")
                            .team("应用运维组").department("平台研发部").pdu("PDU-基础平台")
                            .inspectType("http_status").inspectTarget("web-server-02")
                            .category("application").omrpAddress("http://10.0.2.50:8080")
                            .responsibilityArea("li.si").codeLines(45)
                            .generatedAt("2026-06-09T17:15:00")
                            .sourceIp("10.12.34.56").hostname("ops-sh-07").build()
            );
            when(statsService.detail(any(), any(), any(), any(), any(), any(), eq(1), eq(20)))
                    .thenReturn(PageResult.of(7000L, 1, 20, records));

            mockMvc.perform(get("/api/v1/stats/detail").param("page", "1").param("page_size", "20"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.total").value(7000))
                    .andExpect(jsonPath("$.data.page").value(1))
                    .andExpect(jsonPath("$.data.page_size").value(20))
                    .andExpect(jsonPath("$.data.records[0].track_id").value("trk-20260609-a1b2c3d4"))
                    .andExpect(jsonPath("$.data.records[0].user_id").value("zhang.san"))
                    .andExpect(jsonPath("$.data.records[0].inspect_type").value("disk_usage"))
                    .andExpect(jsonPath("$.data.records[0].code_lines").value(85))
                    .andExpect(jsonPath("$.data.records.length()").value(2));
        }

        @Test
        @DisplayName("多条件筛选")
        void shouldFilterDetail() throws Exception {
            when(statsService.detail(eq("zhang.san"), eq("disk_usage"), eq("infrastructure"),
                    any(), any(), any(), eq(1), eq(20)))
                    .thenReturn(PageResult.of(50L, 1, 20, List.of()));

            mockMvc.perform(get("/api/v1/stats/detail")
                            .param("user_id", "zhang.san")
                            .param("type", "disk_usage")
                            .param("category", "infrastructure")
                            .param("page", "1").param("page_size", "20"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(50));
        }

        @Test
        @DisplayName("空结果分页")
        void shouldReturnEmptyForNoMatch() throws Exception {
            when(statsService.detail(any(), any(), any(), any(), any(), any(), eq(1), eq(20)))
                    .thenReturn(PageResult.of(0L, 1, 20, List.of()));

            mockMvc.perform(get("/api/v1/stats/detail").param("page", "1").param("page_size", "20"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(0))
                    .andExpect(jsonPath("$.data.records.length()").value(0));
        }
    }
}

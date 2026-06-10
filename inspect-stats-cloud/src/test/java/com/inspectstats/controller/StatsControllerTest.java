package com.inspectstats.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.common.PageResult;
import com.inspectstats.dto.*;
import com.inspectstats.service.StatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * StatsController 全接口单元测试 (standalone MockMvc)。
 */
@ExtendWith(MockitoExtension.class)
class StatsControllerTest {

    @Mock private StatsService statsService;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new StatsController(statsService))
                .setControllerAdvice(new com.inspectstats.exception.GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /summary — 默认30天统计")
    void shouldReturnSummaryWithDefaults() throws Exception {
        when(statsService.summary(any(), any(), any()))
                .thenReturn(StatsSummaryResponse.builder()
                        .period(StatsSummaryResponse.PeriodInfo.builder()
                                .start("2026-05-10").end("2026-06-09").build())
                        .totalGenerations(7349L).totalCodeLines(286611L).avgCodeLines(39.0)
                        .activeUsers(20L).activeTeams(6L).activeDepartments(4L).activePdus(4L)
                        .activeClients(3L).activeOmrpInstances(8L)
                        .coverage(Map.of("infrastructure", 1820L, "application", 1450L))
                        .build());

        mockMvc.perform(get("/api/v1/stats/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total_generations").value(7349))
                .andExpect(jsonPath("$.data.active_users").value(20))
                .andExpect(jsonPath("$.data.coverage.infrastructure").value(1820));
    }

    @Test
    @DisplayName("GET /summary — 空数据归零")
    void shouldReturnZeroForEmptyData() throws Exception {
        when(statsService.summary(any(), any(), any()))
                .thenReturn(StatsSummaryResponse.builder()
                        .totalGenerations(0L).totalCodeLines(0L).avgCodeLines(0.0)
                        .activeUsers(0L).activeTeams(0L).activeDepartments(0L)
                        .activePdus(0L).activeOmrpInstances(0L).coverage(Map.of()).build());

        mockMvc.perform(get("/api/v1/stats/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total_generations").value(0));
    }

    @Test
    @DisplayName("GET /by-user — Top3 用户排名")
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
                                        .favoriteType("http_status").build()))
                        .build());

        mockMvc.perform(get("/api/v1/stats/by-user").param("top_n", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ranking[0].user_id").value("zhang.san"))
                .andExpect(jsonPath("$.data.ranking[0].user_name").value("张三"))
                .andExpect(jsonPath("$.data.ranking[0].favorite_type").value("disk_usage"))
                .andExpect(jsonPath("$.data.ranking.length()").value(2));
    }

    @Test
    @DisplayName("GET /by-type — 类型分布")
    void shouldReturnTypeStats() throws Exception {
        when(statsService.byType(any(), any()))
                .thenReturn(TypeStatsResponse.builder()
                        .types(List.of(
                                TypeStatsResponse.TypeStatItem.builder()
                                        .type("disk_usage").category("infrastructure")
                                        .count(520L).userCount(18L).avgPerUser(28.9).build(),
                                TypeStatsResponse.TypeStatItem.builder()
                                        .type("http_status").category("application")
                                        .count(480L).userCount(16L).avgPerUser(30.0).build()))
                        .build());

        mockMvc.perform(get("/api/v1/stats/by-type"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.types[0].type").value("disk_usage"))
                .andExpect(jsonPath("$.data.types[0].count").value(520))
                .andExpect(jsonPath("$.data.types.length()").value(2));
    }

    @Test
    @DisplayName("GET /by-omrp — Top3 OMRP")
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
                                        .avgCodeLines(39.1).activeUsers(17L).build()))
                        .build());

        mockMvc.perform(get("/api/v1/stats/by-omrp").param("top_n", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.omrp_stats[0].omrp_address").value("http://10.0.1.50:8080"))
                .andExpect(jsonPath("$.data.omrp_stats[0].generation_count").value(1200));
    }

    @Test
    @DisplayName("GET /by-department — 部门统计")
    void shouldReturnDepartmentStats() throws Exception {
        when(statsService.byDepartment(any(), any()))
                .thenReturn(List.of(
                        OrgStatsItem.builder().name("平台研发部").generationCount(3200L)
                                .totalCodeLines(124800L).avgCodeLines(39.0)
                                .activeUsers(12L).lastGeneratedAt("2026-06-09T18:30:00").build(),
                        OrgStatsItem.builder().name("数据平台部").generationCount(1500L)
                                .totalCodeLines(58500L).avgCodeLines(39.0)
                                .activeUsers(3L).build()));

        mockMvc.perform(get("/api/v1/stats/by-department"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("平台研发部"))
                .andExpect(jsonPath("$.data[0].generation_count").value(3200))
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    @DisplayName("GET /by-pdu — PDU统计")
    void shouldReturnPduStats() throws Exception {
        when(statsService.byPdu(any(), any()))
                .thenReturn(List.of(
                        OrgStatsItem.builder().name("PDU-基础平台").generationCount(4200L)
                                .totalCodeLines(163800L).avgCodeLines(39.0).activeUsers(13L).build()));

        mockMvc.perform(get("/api/v1/stats/by-pdu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("PDU-基础平台"));
    }

    @Test
    @DisplayName("GET /by-responsibility — 责任田统计")
    void shouldReturnResponsibilityStats() throws Exception {
        when(statsService.byResponsibility(any(), any()))
                .thenReturn(List.of(
                        OrgStatsItem.builder().name("张三").generationCount(500L)
                                .totalCodeLines(19500L).avgCodeLines(39.0).activeUsers(1L).build(),
                        OrgStatsItem.builder().name("李四").generationCount(470L)
                                .totalCodeLines(18330L).avgCodeLines(39.0).activeUsers(1L).build()));

        mockMvc.perform(get("/api/v1/stats/by-responsibility"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("张三"))
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    @DisplayName("GET /by-team — 团队统计")
    void shouldReturnTeamStats() throws Exception {
        when(statsService.byTeam(any(), any()))
                .thenReturn(List.of(
                        OrgStatsItem.builder().name("基础运维组").generationCount(1800L)
                                .totalCodeLines(70200L).avgCodeLines(39.0).activeUsers(5L).build(),
                        OrgStatsItem.builder().name("DBA团队").generationCount(1100L)
                                .totalCodeLines(42900L).avgCodeLines(39.0).activeUsers(3L).build()));

        mockMvc.perform(get("/api/v1/stats/by-team"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("基础运维组"))
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    @DisplayName("GET /trend — 趋势数据")
    void shouldReturnTrend() throws Exception {
        when(statsService.trend(eq("day"), any(), any(), any()))
                .thenReturn(TrendResponse.builder().granularity("day")
                        .points(List.of(
                                TrendResponse.TrendPoint.builder()
                                        .date("2026-06-01").count(200L).uniqueUsers(15L).build(),
                                TrendResponse.TrendPoint.builder()
                                        .date("2026-06-02").count(210L).uniqueUsers(16L).build()))
                        .build());

        mockMvc.perform(get("/api/v1/stats/trend").param("granularity", "day"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.granularity").value("day"))
                .andExpect(jsonPath("$.data.points.length()").value(2))
                .andExpect(jsonPath("$.data.points[0].count").value(200));
    }

    @Test
    @DisplayName("GET /detail — 分页明细")
    void shouldReturnDetailPaginated() throws Exception {
        DetailQueryResponse record = DetailQueryResponse.builder()
                .trackId("trk-20260609-a1b2c3d4").inspectId("insp-abc")
                .userId("zhang.san").userName("张三")
                .team("基础运维组").department("平台研发部").pdu("PDU-基础平台")
                .inspectType("disk_usage").inspectTarget("web-server-01")
                .category("infrastructure").omrpAddress("http://10.0.1.50:8080")
                .responsibilityArea("zhang.san").codeLines(85)
                .generatedAt("2026-06-09T18:30:00").sourceIp("10.53.68.68").hostname("ops-bj-04")
                .build();

        when(statsService.detail(any(), any(), any(), any(), any(), any(), eq(1), eq(20)))
                .thenReturn(PageResult.of(7000L, 1, 20, List.of(record)));

        mockMvc.perform(get("/api/v1/stats/detail").param("page", "1").param("page_size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(7000))
                .andExpect(jsonPath("$.data.records[0].track_id").value("trk-20260609-a1b2c3d4"))
                .andExpect(jsonPath("$.data.records[0].user_id").value("zhang.san"));
    }

    @Test
    @DisplayName("GET /detail — 空结果")
    void shouldReturnEmptyDetail() throws Exception {
        when(statsService.detail(any(), any(), any(), any(), any(), any(), eq(1), eq(20)))
                .thenReturn(PageResult.of(0L, 1, 20, List.of()));

        mockMvc.perform(get("/api/v1/stats/detail").param("page", "1").param("page_size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.records.length()").value(0));
    }
}

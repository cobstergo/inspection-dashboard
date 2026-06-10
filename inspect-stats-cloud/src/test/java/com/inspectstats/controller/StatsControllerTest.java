package com.inspectstats.controller;

import com.inspectstats.dto.*;
import com.inspectstats.common.PageResult;
import com.inspectstats.service.StatsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(StatsController.class)
class StatsControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private StatsService statsService;

    @Test
    void shouldReturnSummary() throws Exception {
        when(statsService.summary(any(), any(), any()))
                .thenReturn(StatsSummaryResponse.builder()
                        .totalGenerations(1234L)
                        .totalCodeLines(45820L)
                        .avgCodeLines(37.1)
                        .activeUsers(25L)
                        .coverage(Map.of("infrastructure", 450L))
                        .build());

        mockMvc.perform(get("/api/v1/stats/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total_generations").value(1234));
    }

    @Test
    void shouldReturnByUserRanking() throws Exception {
        when(statsService.byUser(any(), any(), any(), anyInt()))
                .thenReturn(UserStatsResponse.builder()
                        .ranking(List.of(UserStatsResponse.UserRankItem.builder()
                                .rank(1).userId("u1").userName("test").count(100L).build()))
                        .build());

        mockMvc.perform(get("/api/v1/stats/by-user?top_n=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ranking[0].user_id").value("u1"));
    }

    @Test
    void shouldReturnByType() throws Exception {
        when(statsService.byType(any(), any()))
                .thenReturn(TypeStatsResponse.builder()
                        .types(List.of(TypeStatsResponse.TypeStatItem.builder()
                                .type("disk_usage").category("infrastructure").count(320L).build()))
                        .build());

        mockMvc.perform(get("/api/v1/stats/by-type"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.types[0].type").value("disk_usage"));
    }

    @Test
    void shouldReturnTrend() throws Exception {
        when(statsService.trend(any(), any(), any(), any()))
                .thenReturn(TrendResponse.builder()
                        .granularity("day")
                        .points(List.of(TrendResponse.TrendPoint.builder()
                                .date("2026-06-01").count(45L).uniqueUsers(12L).build()))
                        .build());

        mockMvc.perform(get("/api/v1/stats/trend?granularity=day"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.points[0].count").value(45));
    }

    @Test
    void shouldReturnDetailPaginated() throws Exception {
        when(statsService.detail(any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(PageResult.of(100L, 1, 20, List.of()));

        mockMvc.perform(get("/api/v1/stats/detail?page=1&page_size=20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(100));
    }
}

package com.inspectstats.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.cache.StatsQueryCache;
import com.inspectstats.dto.*;
import com.inspectstats.common.PageResult;
import com.inspectstats.repository.InspectGenerationRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StatsServiceTest {

    @Mock private InspectGenerationRecordRepository recordRepo;
    @Mock private StatsQueryCache queryCache;

    private StatsService service;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper();
        service = new StatsService(recordRepo, queryCache, mapper);
    }

    @Test
    void shouldReturnSummaryWithDefaults() {
        when(recordRepo.totalStats(any(), any())).thenReturn(List.of(new Object[]{1234L, 45820L}));
        when(recordRepo.countByCategory(any(), any())).thenReturn(List.of(
                new Object[]{"infrastructure", 450L},
                new Object[]{"application", 320L}
        ));
        when(recordRepo.countDistinctUsers(any(), any())).thenReturn(25L);
        when(recordRepo.countDistinctTeams(any(), any())).thenReturn(5L);
        when(recordRepo.countDistinctDepartments(any(), any())).thenReturn(4L);
        when(recordRepo.countDistinctPdus(any(), any())).thenReturn(6L);
        when(recordRepo.countDistinctOmrp(any(), any())).thenReturn(3L);

        StatsSummaryResponse resp = service.summary(null, null, null);

        assertNotNull(resp);
        assertEquals(1234L, resp.getTotalGenerations());
        assertEquals(45820L, resp.getTotalCodeLines());
        assertEquals(25L, resp.getActiveUsers());
        assertEquals(2, resp.getCoverage().size());
    }

    @Test
    void shouldReturnUserRanking() {
        when(recordRepo.rankingByUser(any(), any())).thenReturn(List.of(
                new Object[]{"zhang.san", "张三", "infra-a", 156L, LocalDateTime.now()}
        ));
        when(recordRepo.favoriteTypeByUser("zhang.san")).thenReturn(
                List.of(new Object[]{"disk_usage", 50L})
        );

        UserStatsResponse resp = service.byUser(null, null, null, 20);

        assertNotNull(resp);
        assertEquals(1, resp.getRanking().size());
        assertEquals("zhang.san", resp.getRanking().get(0).getUserId());
    }

    @Test
    void shouldReturnTrend() {
        when(recordRepo.trendByDay(any(), any())).thenReturn(List.of(
                new Object[]{java.sql.Date.valueOf("2026-06-01"), 45L, 12L},
                new Object[]{java.sql.Date.valueOf("2026-06-02"), 38L, 10L}
        ));

        TrendResponse resp = service.trend("day", null, null, null);

        assertEquals(2, resp.getPoints().size());
        assertEquals(45L, resp.getPoints().get(0).getCount());
    }

    @Test
    void shouldPaginateDetail() {
        when(recordRepo.detailQuery(any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());

        PageResult<DetailQueryResponse> resp = service.detail(
                null, null, null, null, null, null, 1, 20);

        assertEquals(0, resp.getTotal());
        assertTrue(resp.getRecords().isEmpty());
    }
}

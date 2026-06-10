package com.inspectstats.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.cache.StatsQueryCache;
import com.inspectstats.dto.*;
import com.inspectstats.common.PageResult;
import com.inspectstats.mapper.InspectGenerationRecordMapper;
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

    @Mock private InspectGenerationRecordMapper recordMapper;
    @Mock private StatsQueryCache queryCache;

    private StatsService service;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper();
        service = new StatsService(recordMapper, queryCache, mapper);
    }

    @Test
    void shouldReturnSummaryWithDefaults() {
        when(recordMapper.totalStats(any(), any())).thenReturn(List.of(new Object[]{1234L, 45820L}));
        when(recordMapper.countByCategory(any(), any())).thenReturn(List.of(
                new Object[]{"infrastructure", 450L},
                new Object[]{"application", 320L}
        ));
        when(recordMapper.countDistinctUsers(any(), any())).thenReturn(25L);
        when(recordMapper.countDistinctTeams(any(), any())).thenReturn(5L);
        when(recordMapper.countDistinctDepartments(any(), any())).thenReturn(4L);
        when(recordMapper.countDistinctPdus(any(), any())).thenReturn(6L);
        when(recordMapper.countDistinctOmrp(any(), any())).thenReturn(3L);

        StatsSummaryResponse resp = service.summary(null, null, null);

        assertNotNull(resp);
        assertEquals(1234L, resp.getTotalGenerations());
        assertEquals(45820L, resp.getTotalCodeLines());
        assertEquals(25L, resp.getActiveUsers());
    }

    @Test
    void shouldReturnEmptyForNoData() {
        when(recordMapper.totalStats(any(), any())).thenReturn(List.of());
        when(recordMapper.countByCategory(any(), any())).thenReturn(List.of());
        when(recordMapper.countDistinctUsers(any(), any())).thenReturn(0L);
        when(recordMapper.countDistinctTeams(any(), any())).thenReturn(0L);
        when(recordMapper.countDistinctDepartments(any(), any())).thenReturn(0L);
        when(recordMapper.countDistinctPdus(any(), any())).thenReturn(0L);
        when(recordMapper.countDistinctOmrp(any(), any())).thenReturn(0L);

        StatsSummaryResponse resp = service.summary(null, null, null);

        assertNotNull(resp);
        assertEquals(0L, resp.getTotalGenerations());
    }
}

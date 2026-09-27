package com.inspectstats.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.inspectstats.dto.InspectStatsOverviewResponse;
import com.inspectstats.dto.OpsComparisonResponse;
import com.inspectstats.dto.TopSubmittersResponse;
import com.inspectstats.exception.GlobalExceptionHandler;
import com.inspectstats.service.InspectStatsService;

/**
 * InspectStatsController 单元测试 (standalone MockMvc)。
 *
 * <p>断言 snake_case 字段名：这正是所有 DTO 必须显式写 {@code @JsonProperty} 的原因
 * —— standalone MockMvc 不加载 Spring 的 SNAKE_CASE 命名策略。</p>
 */
@ExtendWith(MockitoExtension.class)
class InspectStatsControllerTest {

    @Mock
    private InspectStatsService statsService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new InspectStatsController(statsService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /overview — 返回 KPI 与各图表数据集")
    void shouldReturnOverview() throws Exception {
        when(statsService.overview(14, null))
                .thenReturn(InspectStatsOverviewResponse.builder()
                        .kpi(InspectStatsOverviewResponse.Kpi.builder()
                                .totalItems(20)
                                .activeItems(16)
                                .activeRate(80.0)
                                .productTypeCount(4)
                                .departmentCount(6)
                                .totalCodeLines(45730)
                                .avgCodeLines(2286)
                                .build())
                        .productTypes(List.of(InspectStatsOverviewResponse.NameValue.builder()
                                .name("分布式")
                                .value(7)
                                .build()))
                        .departments(List.of(InspectStatsOverviewResponse.NameValue.builder()
                                .name("覆盖优化组")
                                .value(4)
                                .build()))
                        .modules(List.of())
                        .versions(List.of())
                        .daily(InspectStatsOverviewResponse.DailySeries.builder()
                                .rangeDays(14)
                                .current(List.of(InspectStatsOverviewResponse.DailyPoint.builder()
                                        .date("2026-09-20")
                                        .label("09-20")
                                        .count(4)
                                        .build()))
                                .previous(List.of())
                                .build())
                        .quarters(List.of(InspectStatsOverviewResponse.QuarterPoint.builder()
                                .quarter("2026Q3")
                                .added(78)
                                .activeCount(20)
                                .build()))
                        .build());

        mockMvc.perform(get("/api/v1/stats/overview").param("range", "14"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.kpi.total_items").value(20))
                .andExpect(jsonPath("$.data.kpi.active_rate").value(80.0))
                .andExpect(jsonPath("$.data.kpi.avg_code_lines").value(2286))
                .andExpect(jsonPath("$.data.product_types[0].name").value("分布式"))
                .andExpect(jsonPath("$.data.departments[0].value").value(4))
                .andExpect(jsonPath("$.data.daily.range_days").value(14))
                .andExpect(jsonPath("$.data.daily.current[0].count").value(4))
                .andExpect(jsonPath("$.data.quarters[0].active_count").value(20));
    }

    @Test
    @DisplayName("GET /overview — range 非法时返回 1001")
    void shouldRejectInvalidRange() throws Exception {
        when(statsService.overview(999, null))
                .thenThrow(new IllegalArgumentException("Invalid range: 999. Allowed: 7, 14, 30, 90"));

        mockMvc.perform(get("/api/v1/stats/overview").param("range", "999"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    @DisplayName("GET /top-submitters — 返回周期信息与提交人排行")
    void shouldReturnTopSubmitters() throws Exception {
        when(statsService.topSubmitters(eq("month"), any(), any()))
                .thenReturn(TopSubmittersResponse.builder()
                        .dimension("month")
                        .startDate("2026-09-01")
                        .endDate("2026-09-21")
                        .totalCount(680)
                        .submitters(List.of(TopSubmittersResponse.Submitter.builder()
                                .empNo("A10256")
                                .empName("张伟")
                                .deptName("无线产品部")
                                .count(184)
                                .share(27.1)
                                .build()))
                        .build());

        mockMvc.perform(get("/api/v1/stats/top-submitters").param("dim", "month"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.dimension").value("month"))
                .andExpect(jsonPath("$.data.start_date").value("2026-09-01"))
                .andExpect(jsonPath("$.data.end_date").value("2026-09-21"))
                .andExpect(jsonPath("$.data.total_count").value(680))
                .andExpect(jsonPath("$.data.submitters[0].emp_no").value("A10256"))
                .andExpect(jsonPath("$.data.submitters[0].emp_name").value("张伟"))
                .andExpect(jsonPath("$.data.submitters[0].dept_name").value("无线产品部"))
                .andExpect(jsonPath("$.data.submitters[0].count").value(184))
                .andExpect(jsonPath("$.data.submitters[0].share").value(27.1));
    }

    @Test
    @DisplayName("GET /top-submitters — dim 非法时返回 1001")
    void shouldRejectInvalidDim() throws Exception {
        when(statsService.topSubmitters(eq("year"), any(), any()))
                .thenThrow(new IllegalArgumentException("Invalid dim: year. Allowed: week, month, quarter"));

        mockMvc.perform(get("/api/v1/stats/top-submitters").param("dim", "year"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    @DisplayName("GET /ops-comparison — 返回期间环比")
    void shouldReturnOpsComparison() throws Exception {
        when(statsService.opsComparison())
                .thenReturn(OpsComparisonResponse.builder()
                        .currentPeriod("2026-Q3")
                        .previousPeriod("2026-Q2")
                        .metrics(List.of(OpsComparisonResponse.Metric.builder()
                                .key("coverage_rate")
                                .name("覆盖率")
                                .current(82.0)
                                .previous(80.6)
                                .change(1.4)
                                .changePct(1.7)
                                .isUp(true)
                                .unit("%")
                                .note("覆盖人数 / 目标人数")
                                .build()))
                        .build());

        mockMvc.perform(get("/api/v1/stats/ops-comparison"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.current_period").value("2026-Q3"))
                .andExpect(jsonPath("$.data.previous_period").value("2026-Q2"))
                .andExpect(jsonPath("$.data.metrics[0].name").value("覆盖率"))
                .andExpect(jsonPath("$.data.metrics[0].change_pct").value(1.7))
                .andExpect(jsonPath("$.data.metrics[0].is_up").value(true));
    }
}

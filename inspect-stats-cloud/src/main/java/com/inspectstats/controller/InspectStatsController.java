package com.inspectstats.controller;

import com.inspectstats.common.ApiResponse;
import com.inspectstats.dto.InspectStatsOverviewResponse;
import com.inspectstats.dto.OpsComparisonResponse;
import com.inspectstats.service.InspectStatsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 巡检项统计运营看板 - 统计接口。
 *
 * <p>支撑页签一「巡检项统计」与页签二「运营对比分析」。</p>
 *
 * <ul>
 *   <li>GET /api/v1/stats/overview —— KPI + 7 张图表数据集</li>
 *   <li>GET /api/v1/stats/ops-comparison —— 运营指标期间环比</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/stats")
public class InspectStatsController {

    private final InspectStatsService statsService;

    public InspectStatsController(InspectStatsService statsService) {
        this.statsService = statsService;
    }

    /**
     * 页签一「巡检项统计」聚合数据。
     *
     * @param range 时间范围（天），支持 7 / 14 / 30 / 90，默认 14
     * @return KPI 与各图表数据集
     */
    @GetMapping("/overview")
    public ApiResponse<InspectStatsOverviewResponse> overview(
            @RequestParam(required = false) Integer range) {
        return ApiResponse.ok(statsService.overview(range));
    }

    /**
     * 页签二「运营对比分析」期间环比。
     *
     * @return 本期 / 上期 / 变化 / 环比 / 说明
     */
    @GetMapping("/ops-comparison")
    public ApiResponse<OpsComparisonResponse> opsComparison() {
        return ApiResponse.ok(statsService.opsComparison());
    }
}

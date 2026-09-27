package com.inspectstats.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.inspectstats.common.ApiResponse;
import com.inspectstats.dto.InspectStatsOverviewResponse;
import com.inspectstats.dto.OpsComparisonResponse;
import com.inspectstats.dto.TopSubmittersResponse;
import com.inspectstats.service.InspectStatsService;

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

    /**
     * 构造控制器。
     *
     * @param statsService 巡检项统计与运营对比分析服务，支撑页签一与页签二
     */
    public InspectStatsController(InspectStatsService statsService) {
        this.statsService = statsService;
    }

    /**
     * 页签一「巡检项统计」聚合数据。
     *
     * @param range       时间范围（天），支持 7 / 14 / 30 / 90，默认 14
     * @param productType 产品类型筛选，可选；传入后 KPI 与全部图表均只统计该类型；对外参数名为 product_type
     * @return KPI 与各图表数据集
     */
    @GetMapping("/overview")
    public ApiResponse<InspectStatsOverviewResponse> overview(
            @RequestParam(required = false) Integer range,
            @RequestParam(name = "product_type", required = false) String productType) {
        return ApiResponse.ok(statsService.overview(range, productType));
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

    /**
     * 「提交人排行」：当前周期内提交量最高的提交人（对应 demo 统计页签的排行卡片）。
     *
     * @param dim         统计维度，支持 week / month / quarter，默认 week
     * @param productType 产品类型筛选，可选；对外参数名为 product_type
     * @param limit       最多返回条数，默认 10
     * @return 周期起止、提交总量与按提交量降序的提交人列表
     */
    @GetMapping("/top-submitters")
    public ApiResponse<TopSubmittersResponse> topSubmitters(
            @RequestParam(required = false) String dim,
            @RequestParam(name = "product_type", required = false) String productType,
            @RequestParam(required = false) Integer limit) {
        return ApiResponse.ok(statsService.topSubmitters(dim, productType, limit));
    }
}

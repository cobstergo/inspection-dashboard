package com.inspectstats.controller;

import com.inspectstats.common.ApiResponse;
import com.inspectstats.common.PageResult;
import com.inspectstats.dto.*;
import com.inspectstats.service.StatsService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 统计查询控制器。
 *
 * <p>提供运营看板所需的所有统计 API：</p>
 * <ul>
 *   <li>总体概览、用户排名、类型分布、OMRP 分析</li>
 *   <li>部门/PDU/责任田/团队分析</li>
 *   <li>趋势图、明细查询</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/stats")
public class StatsController {

    private final StatsService statsService;

    public StatsController(StatsService statsService) {
        this.statsService = statsService;
    }

    /**
     * 总体统计概览。
     * <p>GET /api/v1/stats/summary?start_date=2026-05-01&end_date=2026-06-01&team=infra-team-a</p>
     */
    @GetMapping("/summary")
    public ApiResponse<StatsSummaryResponse> summary(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date,
            @RequestParam(required = false) String team) {
        return ApiResponse.ok(statsService.summary(start_date, end_date, team));
    }

    /**
     * 按用户统计排名。
     * <p>GET /api/v1/stats/by-user?top_n=15&sort_by=count</p>
     */
    @GetMapping("/by-user")
    public ApiResponse<UserStatsResponse> byUser(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date,
            @RequestParam(required = false) String team,
            @RequestParam(defaultValue = "20") int top_n,
            @RequestParam(defaultValue = "count") String sort_by) {
        return ApiResponse.ok(statsService.byUser(start_date, end_date, team, top_n));
    }

    /**
     * 按巡检类型统计。
     */
    @GetMapping("/by-type")
    public ApiResponse<TypeStatsResponse> byType(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byType(start_date, end_date));
    }

    /**
     * 按 OMRP 实例统计。
     */
    @GetMapping("/by-omrp")
    public ApiResponse<OmrpStatsResponse> byOmrp(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date,
            @RequestParam(defaultValue = "20") int top_n) {
        return ApiResponse.ok(statsService.byOmrp(start_date, end_date, top_n));
    }

    /**
     * 按部门统计。
     */
    @GetMapping("/by-department")
    public ApiResponse<List<OrgStatsItem>> byDepartment(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byDepartment(start_date, end_date));
    }

    /**
     * 按 PDU 统计。
     */
    @GetMapping("/by-pdu")
    public ApiResponse<List<OrgStatsItem>> byPdu(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byPdu(start_date, end_date));
    }

    /**
     * 按责任田统计。
     */
    @GetMapping("/by-responsibility")
    public ApiResponse<List<OrgStatsItem>> byResponsibility(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byResponsibility(start_date, end_date));
    }

    /**
     * 按团队统计。
     */
    @GetMapping("/by-team")
    public ApiResponse<List<OrgStatsItem>> byTeam(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byTeam(start_date, end_date));
    }

    /**
     * 生成趋势。
     * <p>GET /api/v1/stats/trend?granularity=day&user_id=zhang.san</p>
     */
    @GetMapping("/trend")
    public ApiResponse<TrendResponse> trend(
            @RequestParam(defaultValue = "day") String granularity,
            @RequestParam(required = false) String user_id,
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.trend(granularity, user_id, start_date, end_date));
    }

    /**
     * 明细查询（分页）。
     * <p>GET /api/v1/stats/detail?page=1&page_size=20&user_id=zhang.san&type=disk_usage&category=infrastructure</p>
     */
    @GetMapping("/detail")
    public ApiResponse<PageResult<DetailQueryResponse>> detail(
            @RequestParam(required = false) String user_id,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String team,
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int page_size) {
        return ApiResponse.ok(statsService.detail(user_id, type, category, team,
                start_date, end_date, page, page_size));
    }
}

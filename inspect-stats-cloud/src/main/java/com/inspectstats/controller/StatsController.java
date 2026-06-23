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
     *
     * @param start_date 开始日期 (yyyy-MM-dd)
     * @param end_date   结束日期 (yyyy-MM-dd)
     * @param team       团队过滤，可选
     * @return 统计概览
     */
    @GetMapping("/summary")
    public ApiResponse<StatsSummaryResponse> summary(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date,
            @RequestParam(required = false) String team) {
        return ApiResponse.ok(statsService.summary(start_date, end_date, team));
    }

    /**
     * 按用户排名统计。
     *
     * @param start_date 开始日期 (yyyy-MM-dd)
     * @param end_date   结束日期 (yyyy-MM-dd)
     * @param team       团队过滤，可选
     * @param top_n      返回前 N 名
     * @return 用户排名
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
     *
     * @param start_date 开始日期 (yyyy-MM-dd)
     * @param end_date   结束日期 (yyyy-MM-dd)
     * @return 类型统计
     */
    @GetMapping("/by-type")
    public ApiResponse<TypeStatsResponse> byType(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byType(start_date, end_date));
    }

    /**
     * 按 OMRP 实例统计。
     *
     * @param start_date 开始日期 (yyyy-MM-dd)
     * @param end_date   结束日期 (yyyy-MM-dd)
     * @param top_n      返回前 N 个实例
     * @return OMRP 统计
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
     *
     * @param start_date 开始日期 (yyyy-MM-dd)
     * @param end_date   结束日期 (yyyy-MM-dd)
     * @return 部门统计列表
     */
    @GetMapping("/by-department")
    public ApiResponse<List<OrgStatsItem>> byDepartment(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byDepartment(start_date, end_date));
    }

    /**
     * 按 PDU 统计。
     *
     * @param start_date 开始日期 (yyyy-MM-dd)
     * @param end_date   结束日期 (yyyy-MM-dd)
     * @return PDU 统计列表
     */
    @GetMapping("/by-pdu")
    public ApiResponse<List<OrgStatsItem>> byPdu(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byPdu(start_date, end_date));
    }

    /**
     * 按责任田统计。
     *
     * @param start_date 开始日期 (yyyy-MM-dd)
     * @param end_date   结束日期 (yyyy-MM-dd)
     * @return 责任田统计列表
     */
    @GetMapping("/by-responsibility")
    public ApiResponse<List<OrgStatsItem>> byResponsibility(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byResponsibility(start_date, end_date));
    }

    /**
     * 按团队统计。
     *
     * @param start_date 开始日期 (yyyy-MM-dd)
     * @param end_date   结束日期 (yyyy-MM-dd)
     * @return 团队统计列表
     */
    @GetMapping("/by-team")
    public ApiResponse<List<OrgStatsItem>> byTeam(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byTeam(start_date, end_date));
    }

    /**
     * 生成趋势。
     *
     * @param granularity 时间粒度 (day/week/month)
     * @param user_id     用户 ID 过滤，可选
     * @param start_date  开始日期 (yyyy-MM-dd)
     * @param end_date    结束日期 (yyyy-MM-dd)
     * @return 趋势数据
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
     *
     * @param user_id   用户 ID 过滤，可选
     * @param type      巡检类型过滤，可选
     * @param category  分类过滤，可选
     * @param team      团队过滤，可选
     * @param start_date 开始日期 (yyyy-MM-dd)，可选
     * @param end_date   结束日期 (yyyy-MM-dd)，可选
     * @param page      页码，默认 1
     * @param page_size 每页条数，默认 20
     * @return 分页的巡检生成明细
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
        DetailQueryRequest req = DetailQueryRequest.builder()
                .userId(user_id)
                .type(type)
                .category(category)
                .team(team)
                .startDate(start_date)
                .endDate(end_date)
                .page(page)
                .pageSize(page_size)
                .build();
        return ApiResponse.ok(statsService.detail(req));
    }
}

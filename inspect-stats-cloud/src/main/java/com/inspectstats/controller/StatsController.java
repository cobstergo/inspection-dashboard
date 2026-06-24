package com.inspectstats.controller;

import com.inspectstats.common.ApiResponse;
import com.inspectstats.common.PageResult;
import com.inspectstats.dto.*;
import com.inspectstats.service.StatsService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Stats query controller.
 *
 * <p>Provides all stats APIs for the operations dashboard:</p>
 * <ul>
 *   <li>overview, user ranking, type distribution, OMRP analysis</li>
 *   <li>department/PDU/responsibility/team analysis</li>
 *   <li>trend chart, detail query</li>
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
     * Overall stats summary.
     *
     * @param start_date start date (yyyy-MM-dd)
     * @param end_date   end date (yyyy-MM-dd)
     * @param team       team filter, optional
     * @return stats summary
     */
    @GetMapping("/summary")
    public ApiResponse<StatsSummaryResponse> summary(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date,
            @RequestParam(required = false) String team) {
        return ApiResponse.ok(statsService.summary(start_date, end_date, team));
    }

    /**
     * User ranking stats.
     *
     * @param start_date start date (yyyy-MM-dd)
     * @param end_date   end date (yyyy-MM-dd)
     * @param team       team filter, optional
     * @param top_n      top N users
     * @return user ranking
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
     * Inspection type stats.
     *
     * @param start_date start date (yyyy-MM-dd)
     * @param end_date   end date (yyyy-MM-dd)
     * @return type stats
     */
    @GetMapping("/by-type")
    public ApiResponse<TypeStatsResponse> byType(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byType(start_date, end_date));
    }

    /**
     * OMRP instance stats.
     *
     * @param start_date start date (yyyy-MM-dd)
     * @param end_date   end date (yyyy-MM-dd)
     * @param top_n      top N instances
     * @return OMRP stats
     */
    @GetMapping("/by-omrp")
    public ApiResponse<OmrpStatsResponse> byOmrp(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date,
            @RequestParam(defaultValue = "20") int top_n) {
        return ApiResponse.ok(statsService.byOmrp(start_date, end_date, top_n));
    }

    /**
     * Department stats.
     *
     * @param start_date start date (yyyy-MM-dd)
     * @param end_date   end date (yyyy-MM-dd)
     * @return department stats list
     */
    @GetMapping("/by-department")
    public ApiResponse<List<OrgStatsItem>> byDepartment(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byDepartment(start_date, end_date));
    }

    /**
     * PDU stats.
     *
     * @param start_date start date (yyyy-MM-dd)
     * @param end_date   end date (yyyy-MM-dd)
     * @return PDU stats list
     */
    @GetMapping("/by-pdu")
    public ApiResponse<List<OrgStatsItem>> byPdu(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byPdu(start_date, end_date));
    }

    /**
     * Responsibility area stats.
     *
     * @param start_date start date (yyyy-MM-dd)
     * @param end_date   end date (yyyy-MM-dd)
     * @return responsibility area stats list
     */
    @GetMapping("/by-responsibility")
    public ApiResponse<List<OrgStatsItem>> byResponsibility(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byResponsibility(start_date, end_date));
    }

    /**
     * Team stats.
     *
     * @param start_date start date (yyyy-MM-dd)
     * @param end_date   end date (yyyy-MM-dd)
     * @return team stats list
     */
    @GetMapping("/by-team")
    public ApiResponse<List<OrgStatsItem>> byTeam(
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date) {
        return ApiResponse.ok(statsService.byTeam(start_date, end_date));
    }

    /**
     * Generation trend.
     *
     * @param granularity time granularity (day/week/month)
     * @param user_id     user ID filter, optional
     * @param start_date  start date (yyyy-MM-dd)
     * @param end_date    end date (yyyy-MM-dd)
     * @return trend data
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
     * Detail query (paginated).
     *
     * @param user_id   user ID filter, optional
     * @param type      inspection type filter, optional
     * @param category  category filter, optional
     * @param team      team filter, optional
     * @param start_date start date (yyyy-MM-dd), optional
     * @param end_date   end date (yyyy-MM-dd), optional
     * @param page      page number, default 1
     * @param page_size page size, default 20
     * @return paginated inspection generation details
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

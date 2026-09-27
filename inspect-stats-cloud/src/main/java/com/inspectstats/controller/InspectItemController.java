package com.inspectstats.controller;

import com.inspectstats.common.ApiResponse;
import com.inspectstats.common.PageResult;
import com.inspectstats.dto.InspectItemQueryRequest;
import com.inspectstats.dto.InspectItemResponse;
import com.inspectstats.service.InspectItemService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 巡检项明细接口。
 *
 * <p>支撑页签三「巡检项基本信息」与页签四「最新更新的巡检项」。</p>
 *
 * <ul>
 *   <li>GET /api/v1/items —— 全字段明细，支持产品类型筛选 / 关键字搜索 / 排序 / 分页</li>
 *   <li>GET /api/v1/items/recent —— 同上，但按提交时间过滤并默认倒序</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/items")
public class InspectItemController {

    private final InspectItemService itemService;

    /**
     * 构造控制器。
     *
     * @param itemService 巡检项明细查询服务，页签三「巡检项基本信息」与页签四「最新更新的巡检项」共用
     */
    public InspectItemController(InspectItemService itemService) {
        this.itemService = itemService;
    }

    /**
     * 页签三：巡检项基本信息明细。
     *
     * @param product_type 产品类型筛选（分布式/闪存/超融合/数据保护），全部时不传
     * @param keyword      关键字，匹配 ID / 中英文名 / 模块 / 型号 / 版本 / 产品类型 / 提交人 / 工号
     * @param sort_by      排序字段，默认 item_id
     * @param sort_dir     排序方向 asc / desc，默认 asc
     * @param page         页码，默认 1
     * @param page_size    每页条数，默认 20
     * @return 分页明细
     */
    @GetMapping
    public ApiResponse<PageResult<InspectItemResponse>> list(
            @RequestParam(required = false) String product_type,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String sort_by,
            @RequestParam(required = false) String sort_dir,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int page_size) {

        InspectItemQueryRequest request = InspectItemQueryRequest.builder()
                .productType(product_type)
                .keyword(keyword)
                .sortBy(sort_by)
                .sortDir(sort_dir)
                .page(page)
                .pageSize(page_size)
                .build();
        return ApiResponse.ok(itemService.queryItems(request));
    }

    /**
     * 页签四：最新更新的巡检项（按提交时间降序）。
     *
     * @param product_type 产品类型筛选，全部时不传
     * @param keyword      关键字，同页签三
     * @param start_date   起始日期 yyyy-MM-dd，默认近 14 天
     * @param end_date     结束日期 yyyy-MM-dd，默认今天
     * @param sort_by      排序字段，默认 submit_time
     * @param sort_dir     排序方向 asc / desc，默认 desc
     * @param page         页码，默认 1
     * @param page_size    每页条数，默认 20
     * @return 分页明细（含提交时间）
     */
    @GetMapping("/recent")
    public ApiResponse<PageResult<InspectItemResponse>> recent(
            @RequestParam(required = false) String product_type,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String start_date,
            @RequestParam(required = false) String end_date,
            @RequestParam(required = false) String sort_by,
            @RequestParam(required = false) String sort_dir,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int page_size) {

        InspectItemQueryRequest request = InspectItemQueryRequest.builder()
                .productType(product_type)
                .keyword(keyword)
                .startDate(start_date)
                .endDate(end_date)
                .sortBy(sort_by)
                .sortDir(sort_dir)
                .page(page)
                .pageSize(page_size)
                .build();
        return ApiResponse.ok(itemService.queryRecent(request));
    }
}

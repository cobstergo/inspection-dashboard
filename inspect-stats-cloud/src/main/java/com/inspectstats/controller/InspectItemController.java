package com.inspectstats.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.inspectstats.common.ApiResponse;
import com.inspectstats.common.PageResult;
import com.inspectstats.dto.InspectItemQueryRequest;
import com.inspectstats.dto.InspectItemResponse;
import com.inspectstats.service.InspectItemService;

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
     * @param productType 产品类型筛选（分布式/闪存/超融合/数据保护），全部时不传；对外参数名为 product_type
     * @param keyword     关键字，匹配 ID / 中英文名 / 模块 / 型号 / 版本 / 产品类型 / 提交人 / 工号
     * @param sortBy      排序字段，默认 item_id；对外参数名为 sort_by
     * @param sortDir     排序方向 asc / desc，默认 asc；对外参数名为 sort_dir
     * @param page        页码，默认 1
     * @param pageSize    每页条数，默认 20；对外参数名为 page_size
     * @return 分页明细
     */
    @GetMapping
    public ApiResponse<PageResult<InspectItemResponse>> list(
            @RequestParam(name = "product_type", required = false) String productType,
            @RequestParam(required = false) String keyword,
            @RequestParam(name = "sort_by", required = false) String sortBy,
            @RequestParam(name = "sort_dir", required = false) String sortDir,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {

        InspectItemQueryRequest request = InspectItemQueryRequest.builder()
                .productType(productType)
                .keyword(keyword)
                .sortBy(sortBy)
                .sortDir(sortDir)
                .page(page)
                .pageSize(pageSize)
                .build();
        return ApiResponse.ok(itemService.queryItems(request));
    }

    /**
     * 页签四：最新更新的巡检项（按提交时间降序）。
     *
     * @param productType 产品类型筛选，全部时不传；对外参数名为 product_type
     * @param keyword     关键字，同页签三
     * @param startDate   起始日期 yyyy-MM-dd，默认近 14 天；对外参数名为 start_date
     * @param endDate     结束日期 yyyy-MM-dd，默认今天；对外参数名为 end_date
     * @param sortBy      排序字段，默认 submit_time；对外参数名为 sort_by
     * @param sortDir     排序方向 asc / desc，默认 desc；对外参数名为 sort_dir
     * @param page        页码，默认 1
     * @param pageSize    每页条数，默认 20；对外参数名为 page_size
     * @return 分页明细（含提交时间）
     */
    @GetMapping("/recent")
    public ApiResponse<PageResult<InspectItemResponse>> recent(
            @RequestParam(name = "product_type", required = false) String productType,
            @RequestParam(required = false) String keyword,
            @RequestParam(name = "start_date", required = false) String startDate,
            @RequestParam(name = "end_date", required = false) String endDate,
            @RequestParam(name = "sort_by", required = false) String sortBy,
            @RequestParam(name = "sort_dir", required = false) String sortDir,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {

        InspectItemQueryRequest request = InspectItemQueryRequest.builder()
                .productType(productType)
                .keyword(keyword)
                .startDate(startDate)
                .endDate(endDate)
                .sortBy(sortBy)
                .sortDir(sortDir)
                .page(page)
                .pageSize(pageSize)
                .build();
        return ApiResponse.ok(itemService.queryRecent(request));
    }
}

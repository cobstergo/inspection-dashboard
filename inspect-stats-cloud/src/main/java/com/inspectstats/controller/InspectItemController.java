package com.inspectstats.controller;

import org.springframework.web.bind.annotation.BindParam;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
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
 *
 * <p>两个接口的查询参数都绑定到 {@link ItemQueryParams}，方法签名只留一个入参。</p>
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
     * @param params 查询参数（产品类型 / 关键字 / 排序 / 分页），由查询串绑定，见 {@link ItemQueryParams}
     * @return 分页明细；页码越界时 {@code records} 为空列表
     */
    @GetMapping
    public ApiResponse<PageResult<InspectItemResponse>> list(@ModelAttribute ItemQueryParams params) {
        return ApiResponse.ok(itemService.queryItems(params.toQueryRequest()));
    }

    /**
     * 页签四：最新更新的巡检项（按提交时间降序）。
     *
     * @param params 查询参数，比页签三多出 {@code start_date} / {@code end_date}，见 {@link ItemQueryParams}
     * @return 分页明细（含提交时间）
     */
    @GetMapping("/recent")
    public ApiResponse<PageResult<InspectItemResponse>> recent(@ModelAttribute ItemQueryParams params) {
        return ApiResponse.ok(itemService.queryRecent(params.toQueryRequest()));
    }

    /**
     * 页签三 / 四共用的查询参数，由 Spring 从查询串绑定。
     *
     * <p><b>为什么收成一个对象</b>：两个接口原本各有 6~8 个平铺的 {@code @RequestParam}，
     * 方法签名读起来是一串名字，增删参数时要同时改签名、Javadoc 与调用点。收成 record 后
     * 签名只剩一个入参，参数的含义与对外名字都写在下面这张字段表里。</p>
     *
     * <p><b>对外参数名保持不变</b>：{@code product_type} 这类下划线名是既有接口契约，
     * 用 {@link BindParam} 显式声明，Java 侧字段仍是 camelCase。
     * （Spring Framework 6.1 起，{@code @ModelAttribute} 支持构造器绑定 +
     * {@code @BindParam} 指定参数名。）</p>
     *
     * <p><b>分页字段用包装类型</b>：查询串没传时是 {@code null}，由
     * {@link #toQueryRequest()} 决定「沿用默认值」；若写成基本类型，缺省会变成 0，
     * 而 0 在这里没有意义（页码从 1 开始）。</p>
     *
     * @param productType 产品类型筛选（分布式/闪存/超融合/数据保护），全部时不传；对外参数名 product_type
     * @param keyword     关键字，匹配 ID / 中英文名 / 模块 / 型号 / 版本 / 产品类型 / 提交人 / 工号
     * @param startDate   起始日期 yyyy-MM-dd，仅页签四使用，默认近 14 天；对外参数名 start_date
     * @param endDate     结束日期 yyyy-MM-dd，仅页签四使用，默认今天；对外参数名 end_date
     * @param sortBy      排序字段，取值受白名单限制（页签三默认 item_id、页签四默认 submit_time）；对外参数名 sort_by
     * @param sortDir     排序方向 asc / desc（页签三默认 asc、页签四默认 desc）；对外参数名 sort_dir
     * @param page        页码，从 1 开始；不传则用服务层默认值
     * @param pageSize    每页条数，上限 200；不传则用服务层默认值；对外参数名 page_size
     */
    public record ItemQueryParams(
            @BindParam("product_type") String productType,
            String keyword,
            @BindParam("start_date") String startDate,
            @BindParam("end_date") String endDate,
            @BindParam("sort_by") String sortBy,
            @BindParam("sort_dir") String sortDir,
            Integer page,
            @BindParam("page_size") Integer pageSize) {
        /**
         * 转成服务层查询条件。
         *
         * <p>排序字段的默认值不在这里定：页签三默认 {@code item_id}、页签四默认
         * {@code submit_time}，由 {@code InspectItemService} 按页签决定 ——
         * 那属于业务口径，控制器只负责把「传了什么」原样带过去。</p>
         *
         * @return 服务层查询条件；分页未传时沿用 {@code InspectItemQueryRequest} 上的
         *         {@code @Builder.Default}（1 / 20），不会变成 0
         */
        public InspectItemQueryRequest toQueryRequest() {
            // 用 var 承接 Lombok 生成的 builder：它的类型名是 InspectItemQueryRequestBuilder，
            // 写全了只是噪音，而这里只需要「继续链式调用」这一点信息
            var builder = InspectItemQueryRequest.builder()
                    .productType(productType)
                    .keyword(keyword)
                    .startDate(startDate)
                    .endDate(endDate)
                    .sortBy(sortBy)
                    .sortDir(sortDir);
            // 只有查询串真的带了才覆盖，否则保留 DTO 的默认值
            if (page != null) {
                builder.page(page);
            }
            if (pageSize != null) {
                builder.pageSize(pageSize);
            }
            return builder.build();
        }
    }
}

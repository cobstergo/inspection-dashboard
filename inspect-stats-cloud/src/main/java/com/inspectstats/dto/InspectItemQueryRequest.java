package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 巡检项明细查询条件，由 Controller 组装后交给 Service。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InspectItemQueryRequest {

    /** 产品类型筛选：全部时不传 */
    @JsonProperty("product_type")
    private String productType;

    /** 关键字：匹配 ID / 中英文名 / 模块 / 型号 / 版本 / 产品类型 / 提交人 / 工号 / 分类 */
    private String keyword;

    /** 起始日期 yyyy-MM-dd，仅页签四使用 */
    @JsonProperty("start_date")
    private String startDate;

    /** 结束日期 yyyy-MM-dd，仅页签四使用 */
    @JsonProperty("end_date")
    private String endDate;

    /** 排序字段，取值受白名单限制，默认 submit_time */
    @JsonProperty("sort_by")
    private String sortBy;

    /** 排序方向 asc / desc，默认 desc */
    @JsonProperty("sort_dir")
    private String sortDir;

    /** 页码，从 1 开始 */
    @Builder.Default
    private int page = 1;

    /** 每页条数 */
    @Builder.Default
    @JsonProperty("page_size")
    private int pageSize = 20;
}

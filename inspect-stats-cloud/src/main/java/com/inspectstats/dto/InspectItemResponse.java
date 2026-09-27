package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 巡检项明细行，供页签三「巡检项基本信息」与页签四「最新更新的巡检项」共用。
 *
 * <p>字段与数据库中英文字段映射见 docs/巡检统计运营看板设计文档.md 第 9 章。</p>
 *
 * <p><b>字段保持可空是有意的</b>：{@code insp_item} 的模块、产品类型、版本范围等列
 * 本来就允许为空（上报占位登记的巡检项就是「只有ID和名称」），前端要靠 {@code null}
 * 与空串的区别来决定显示空白还是 {@code -}。因此这里是 {@code Optional} 的落地边界 ——
 * 服务层算完统一 {@code orElse(null)}，DTO 里不放 {@code Optional}
 * （Jackson 会把它序列化成对象，破坏契约）。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InspectItemResponse {

    /** 检查项ID，如 INS-WL-0012 */
    @JsonProperty("item_id")
    private String itemId;

    /** 所属模块编码（= 叶子部门的 dept_id，模块即 department 的叶子节点） */
    @JsonProperty("module_code")
    private String moduleCode;

    /** 所属模块名称（department.dept_name，叶子节点） */
    @JsonProperty("module_name")
    private String moduleName;

    /** 检查项名称(中文) */
    @JsonProperty("item_name_cn")
    private String itemNameCn;

    /** 检查项名称(英文) */
    @JsonProperty("item_name_en")
    private String itemNameEn;

    /** 检查分类 */
    @JsonProperty("check_category")
    private String checkCategory;

    /** 检查项分类 */
    @JsonProperty("item_category")
    private String itemCategory;

    /** 版本范围 */
    @JsonProperty("version_range")
    private String versionRange;

    /** 产品型号 */
    @JsonProperty("product_model")
    private String productModel;

    /** 产品类型：分布式 / 闪存 / 超融合 / 数据保护 */
    @JsonProperty("product_type")
    private String productType;

    /** OMRP 链接 */
    @JsonProperty("omrp_link")
    private String omrpLink;

    /** 推送/非推送：1 推送，0 非推送 */
    @JsonProperty("is_push")
    private Integer isPush;

    /** 巡检项现网耗时（秒） */
    @JsonProperty("onnet_cost_seconds")
    private Double onnetCostSeconds;

    /** 巡检项代码行数 */
    @JsonProperty("code_lines")
    private Integer codeLines;

    /** 活跃标志：1 活跃，0 非活跃 */
    @JsonProperty("is_active")
    private Integer isActive;

    /** 最新提交人工号 */
    @JsonProperty("emp_no")
    private String empNo;

    /** 最新提交人姓名 */
    @JsonProperty("emp_name")
    private String empName;

    /** 提交人所属部门名称（叶子部门） */
    @JsonProperty("dept_name")
    private String deptName;

    /** 提交人部门一至三层路径，如「网络产品线 > 无线产品部 > 无线研发中心」 */
    @JsonProperty("dept_path")
    private String deptPath;

    /** 提交人部门完整一至六层路径（无层级时不足六段） */
    @JsonProperty("dept_path_full")
    private String deptPathFull;

    /** 最新提交时间 yyyy-MM-dd HH:mm:ss */
    @JsonProperty("submit_time")
    private String submitTime;
}

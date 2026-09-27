package com.inspectstats.dto;

import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * Inspection report request body, maps to POST /api/v1/inspect/report.
 *
 * <p><b>最小可用报文</b>：仓库现在只需要「工号 + 巡检项ID + OMRP 链接」这三项关键信息 ——
 * 上报接口只落一条提交记录，员工资料由 {@code EmployeeSyncService} 按工号补全，
 * 巡检项资料来自巡检项目录（上报的巡检项不在目录里时会自动登记一条占位记录）。
 * 因此报文里其余字段都是可选的：</p>
 *
 * <pre>
 * {
 *   "reporter":      { "user_id":     "zhang.san" },              // 必填（工号）
 *   "inspect_item":  { "inspect_id":  "INS-WL-0012",              // 必填（巡检项ID）
 *                      "type":        "disk_usage",                // 必填
 *                      "target":      "web-server-01",            // 必填
 *                      "category":    "infrastructure",           // 必填
 *                      "omrp_address":"http://10.0.1.50:8080",    // 必填（OMRP 链接）
 *                      "responsibility_area": "zhang.san" },      // 必填
 *   "generation":    { }                                          // 必填但可为空对象
 * }
 * </pre>
 *
 * <p>注意 {@code generation} 本身仍不能缺省（缺了会 400），
 * 但里面的 {@code generated_at}、{@code code_lines} 都已放宽为可选。</p>
 */
@Data
public class ReportRequest {

    /** 上报人信息，必填 */
    @Valid
    @NotNull(message = "reporter must not be null")
    @JsonProperty("reporter")
    private ReporterInfo reporter;

    /** 巡检项信息，必填 */
    @Valid
    @NotNull(message = "inspect_item must not be null")
    @JsonProperty("inspect_item")
    private InspectItemInfo inspectItem;

    /** 生成信息（模板、版本、生成时间、代码行数），必填 */
    @Valid
    @NotNull(message = "generation must not be null")
    @JsonProperty("generation")
    private GenerationInfo generation;

    /**
     * 上报人信息（报文必填段）。
     *
     * <p>目前只需要工号 —— 姓名、团队、部门都不在报文里，落库时由
     * {@code EmployeeSyncService} 按工号另行补全。</p>
     */
    @Data
    public static class ReporterInfo {
        /**
         * 上报人工号，必填。
         *
         * <p>目前是上报人的唯一标识；姓名、团队、部门未纳入报文，落库时相应列为 null 或占位值。</p>
         */
        @NotBlank(message = "user_id must not be blank")
        @Size(max = 32, message = "user_id must not exceed 32 characters")
        @JsonProperty("user_id")
        private String userId;
    }

    /**
     * 巡检项信息（报文必填段）。
     *
     * <p>当前只有 {@code inspect_id} 与 {@code omrp_address} 会落到业务数据上
     * （前者定位巡检项、必要时登记占位记录，后者写入提交记录留痕），
     * 其余字段仍按必填校验，用于报文兼容与日志排查。</p>
     */
    @Data
    public static class InspectItemInfo {
        /** 巡检项 ID，必填；同一巡检项多次上报会产生多条记录 */
        @NotBlank(message = "inspect_id must not be blank")
        @Size(max = 32, message = "inspect_id must not exceed 32 characters")
        @JsonProperty("inspect_id")
        private String inspectId;

        /** 巡检类型编码，必填；取值应对应 inspect_types 字典表中的 type_code */
        @NotBlank(message = "type must not be blank")
        @Size(max = 64, message = "type must not exceed 64 characters")
        private String type;

        /** 巡检目标，必填；通常是主机名或 IP */
        @NotBlank(message = "target must not be blank")
        @Size(max = 255, message = "target must not exceed 255 characters")
        private String target;

        /** 巡检目标的可读名称，可选，仅用于展示 */
        @Size(max = 255, message = "target_friendly_name must not exceed 255 characters")
        @JsonProperty("target_friendly_name")
        private String targetFriendlyName;

        /** 检查分类（大类），必填；应与类型字典中该类型的分类保持一致，否则分类统计会失真 */
        @NotBlank(message = "category must not be blank")
        private String category;

        /** OMRP 实例地址，必填；按原值存储、不做归一化，实例维度统计以其分组 */
        @NotBlank(message = "omrp_address must not be blank")
        @Size(max = 512, message = "omrp_address must not exceed 512 characters")
        @JsonProperty("omrp_address")
        private String omrpAddress;

        /** 责任田 / 责任人标识，必填 */
        @NotBlank(message = "responsibility_area must not be blank")
        @Size(max = 128, message = "responsibility_area must not exceed 128 characters")
        @JsonProperty("responsibility_area")
        private String responsibilityArea;

        /** 巡检参数键值对，可选；落库前会序列化为 JSON 对象字符串，为空则不落库 */
        private Map<String, Object> parameters;
    }

    /**
     * 生成信息（报文必填段，但内部字段全部可选）。
     *
     * <p>两个字段会真正影响落库结果：{@code generated_at} 决定提交记录的
     * {@code submit_time}，{@code template_version} 决定版本号。两者缺省时分别退化为
     * 服务端当前时间与占位版本 {@code unknown}。</p>
     */
    @Data
    public static class GenerationInfo {
        /** 使用的巡检模板名称，可选 */
        @Size(max = 128, message = "template_name must not exceed 128 characters")
        @JsonProperty("template_name")
        private String templateName;

        /** 模板版本号，可选 */
        @Size(max = 64, message = "template_version must not exceed 64 characters")
        @JsonProperty("template_version")
        private String templateVersion;

        /** 地端 CLI 版本号，可选；用于排查版本兼容问题 */
        @JsonProperty("cli_version")
        private String cliVersion;

        /**
         * 地端生成时间，**可选**。
         *
         * <p>优先按带时区偏移的 ISO-8601 解析（如 {@code 2026-06-09T18:30:00+08:00}），
         * 也兼容不带时区的本地时间格式；统计口径中的「生成时间」即取此值。</p>
         *
         * <p>缺失或无法解析时**退化为服务端当前时间**，因此不是必填项
         * —— 提交记录的 {@code submit_time} 会取该值。</p>
         */
        @JsonProperty("generated_at")
        private String generatedAt;

        /** 采集源 IP，可选 */
        @Size(max = 64, message = "source_ip must not exceed 64 characters")
        @JsonProperty("source_ip")
        private String sourceIp;

        /** 采集主机名，可选 */
        @Size(max = 255, message = "hostname must not exceed 255 characters")
        private String hostname;

        /**
         * 本次生成的代码行数，**可选**，只做非负校验。
         *
         * <p>当前入库**不使用**该值 —— 巡检项的代码行数来自巡检项目录
         * （{@code insp_item.code_lines}），上报不再维护它。带负数仍会被校验拦截。</p>
         */
        @PositiveOrZero(message = "code_lines must be >= 0")
        @JsonProperty("code_lines")
        private Integer codeLines;
    }
}

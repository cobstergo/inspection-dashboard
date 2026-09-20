package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

import java.util.Map;

/**
 * Inspection report request body, maps to POST /api/v1/inspect/report.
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

    @Data
    public static class ReporterInfo {
        /**
         * 上报人工号，必填。
         *
         * <p>目前是上报人的唯一标识；姓名、团队、部门未纳入报文，落库时相应列为 null 或占位值。</p>
         */
        @NotBlank(message = "user_id must not be blank")
        @JsonProperty("user_id")
        private String userId;
    }

    @Data
    public static class InspectItemInfo {
        /** 巡检项 ID，必填；同一巡检项多次上报会产生多条记录 */
        @NotBlank(message = "inspect_id must not be blank")
        @JsonProperty("inspect_id")
        private String inspectId;

        /** 巡检类型编码，必填；取值应对应 inspect_types 字典表中的 type_code */
        @NotBlank(message = "type must not be blank")
        private String type;

        /** 巡检目标，必填；通常是主机名或 IP */
        @NotBlank(message = "target must not be blank")
        private String target;

        /** 巡检目标的可读名称，可选，仅用于展示 */
        @JsonProperty("target_friendly_name")
        private String targetFriendlyName;

        /** 检查分类（大类），必填；应与类型字典中该类型的分类保持一致，否则分类统计会失真 */
        @NotBlank(message = "category must not be blank")
        private String category;

        /** OMRP 实例地址，必填；按原值存储、不做归一化，实例维度统计以其分组 */
        @NotBlank(message = "omrp_address must not be blank")
        @JsonProperty("omrp_address")
        private String omrpAddress;

        /** 责任田 / 责任人标识，必填 */
        @NotBlank(message = "responsibility_area must not be blank")
        @JsonProperty("responsibility_area")
        private String responsibilityArea;

        /** 巡检参数键值对，可选；落库前会序列化为 JSON 对象字符串，为空则不落库 */
        private Map<String, Object> parameters;
    }

    @Data
    public static class GenerationInfo {
        /** 使用的巡检模板名称，可选 */
        @JsonProperty("template_name")
        private String templateName;

        /** 模板版本号，可选 */
        @JsonProperty("template_version")
        private String templateVersion;

        /** 地端 CLI 版本号，可选；用于排查版本兼容问题 */
        @JsonProperty("cli_version")
        private String cliVersion;

        /**
         * 地端生成时间，必填。
         *
         * <p>优先按带时区偏移的 ISO-8601 解析（如 {@code 2026-06-09T18:30:00+08:00}），
         * 也兼容不带时区的本地时间格式；统计口径中的「生成时间」即取此值。</p>
         */
        @NotBlank(message = "generated_at must not be blank")
        @JsonProperty("generated_at")
        private String generatedAt;

        /** 采集源 IP，可选 */
        @JsonProperty("source_ip")
        private String sourceIp;

        /** 采集主机名，可选 */
        private String hostname;

        /** 本次生成的代码行数，必填且非负；缺失或为负数会被校验拦截 */
        @PositiveOrZero(message = "code_lines must be >= 0")
        @JsonProperty("code_lines")
        @NotNull(message = "code_lines must not be null")
        private Integer codeLines;
    }
}

package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

import java.util.Map;

/**
 * 巡检项上报请求体，对应 POST /api/v1/inspect/report。
 */
@Data
public class ReportRequest {

    @Valid
    @NotNull(message = "reporter 不能为空")
    @JsonProperty("reporter")
    private ReporterInfo reporter;

    @Valid
    @NotNull(message = "inspect_item 不能为空")
    @JsonProperty("inspect_item")
    private InspectItemInfo inspectItem;

    @Valid
    @NotNull(message = "generation 不能为空")
    @JsonProperty("generation")
    private GenerationInfo generation;

    @Data
    public static class ReporterInfo {
        @NotBlank(message = "user_id 不能为空")
        @JsonProperty("user_id")
        private String userId;

        @JsonProperty("user_name")
        private String userName;

        private String team;

        @NotBlank(message = "department 不能为空")
        private String department;

        @NotBlank(message = "pdu 不能为空")
        private String pdu;
    }

    @Data
    public static class InspectItemInfo {
        @NotBlank(message = "inspect_id 不能为空")
        @JsonProperty("inspect_id")
        private String inspectId;

        @NotBlank(message = "type 不能为空")
        private String type;

        @NotBlank(message = "target 不能为空")
        private String target;

        @JsonProperty("target_friendly_name")
        private String targetFriendlyName;

        @NotBlank(message = "category 不能为空")
        private String category;

        @NotBlank(message = "omrp_address 不能为空")
        @JsonProperty("omrp_address")
        private String omrpAddress;

        @NotBlank(message = "responsibility_area 不能为空")
        @JsonProperty("responsibility_area")
        private String responsibilityArea;

        private Map<String, Object> parameters;
    }

    @Data
    public static class GenerationInfo {
        @JsonProperty("template_name")
        private String templateName;

        @JsonProperty("template_version")
        private String templateVersion;

        @JsonProperty("cli_version")
        private String cliVersion;

        @NotBlank(message = "generated_at 不能为空")
        @JsonProperty("generated_at")
        private String generatedAt;

        @JsonProperty("source_ip")
        private String sourceIp;

        private String hostname;

        @PositiveOrZero(message = "code_lines 必须 >= 0")
        @JsonProperty("code_lines")
        @NotNull(message = "code_lines 不能为空")
        private Integer codeLines;
    }
}

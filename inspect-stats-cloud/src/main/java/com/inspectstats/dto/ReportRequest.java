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

    @Valid
    @NotNull(message = "reporter must not be null")
    @JsonProperty("reporter")
    private ReporterInfo reporter;

    @Valid
    @NotNull(message = "inspect_item must not be null")
    @JsonProperty("inspect_item")
    private InspectItemInfo inspectItem;

    @Valid
    @NotNull(message = "generation must not be null")
    @JsonProperty("generation")
    private GenerationInfo generation;

    @Data
    public static class ReporterInfo {
        @NotBlank(message = "user_id must not be blank")
        @JsonProperty("user_id")
        private String userId;
    }

    @Data
    public static class InspectItemInfo {
        @NotBlank(message = "inspect_id must not be blank")
        @JsonProperty("inspect_id")
        private String inspectId;

        @NotBlank(message = "type must not be blank")
        private String type;

        @NotBlank(message = "target must not be blank")
        private String target;

        @JsonProperty("target_friendly_name")
        private String targetFriendlyName;

        @NotBlank(message = "category must not be blank")
        private String category;

        @NotBlank(message = "omrp_address must not be blank")
        @JsonProperty("omrp_address")
        private String omrpAddress;

        @NotBlank(message = "responsibility_area must not be blank")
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

        @NotBlank(message = "generated_at must not be blank")
        @JsonProperty("generated_at")
        private String generatedAt;

        @JsonProperty("source_ip")
        private String sourceIp;

        private String hostname;

        @PositiveOrZero(message = "code_lines must be >= 0")
        @JsonProperty("code_lines")
        @NotNull(message = "code_lines must not be null")
        private Integer codeLines;
    }
}

package com.inspectstats.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 巡检生成记录实体，对应 {@code inspect_generation_records} 表。
 * <p>与设计文档 6.1.1 完全一致。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "inspect_generation_records")
public class InspectGenerationRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 云端追踪ID（唯一） */
    @Column(name = "track_id", length = 64, nullable = false, unique = true)
    private String trackId;

    /** 巡检项ID */
    @Column(name = "inspect_id", length = 128, nullable = false)
    private String inspectId;

    /** 请求ID（幂等键） */
    @Column(name = "request_id", length = 64, nullable = false, unique = true)
    private String requestId;

    // ---- 用户信息 ----
    @Column(name = "user_id", length = 128, nullable = false)
    private String userId;

    @Column(name = "user_name", length = 128)
    private String userName;

    @Column(name = "team", length = 128)
    private String team;

    @Column(name = "department", length = 128, nullable = false)
    private String department;

    @Column(name = "pdu", length = 128, nullable = false)
    private String pdu;

    // ---- 巡检项信息 ----
    @Column(name = "inspect_type", length = 64, nullable = false)
    private String inspectType;

    @Column(name = "inspect_target", length = 256, nullable = false)
    private String inspectTarget;

    @Column(name = "target_friendly_name", length = 256)
    private String targetFriendlyName;

    @Column(name = "category", length = 32, nullable = false)
    private String category;

    @Column(name = "omrp_address", length = 512, nullable = false)
    private String omrpAddress;

    @Column(name = "responsibility_area", length = 128, nullable = false)
    private String responsibilityArea;

    @Column(name = "parameters", columnDefinition = "TEXT")
    private String parameters;

    // ---- 生成元信息 ----
    @Column(name = "template_name", length = 128)
    private String templateName;

    @Column(name = "template_version", length = 16)
    private String templateVersion;

    @Column(name = "cli_version", length = 16)
    private String cliVersion;

    // ---- 来源信息 ----
    @Column(name = "client_id", length = 128, nullable = false)
    private String clientId;

    @Column(name = "source_ip", length = 45)
    private String sourceIp;

    @Column(name = "hostname", length = 256)
    private String hostname;

    // ---- 代码产出 ----
    @Column(name = "code_lines", nullable = false)
    private Integer codeLines;

    // ---- 时间 ----
    @Column(name = "generated_at", nullable = false)
    private LocalDateTime generatedAt;

    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt;

    @PrePersist
    public void prePersist() {
        if (recordedAt == null) {
            recordedAt = LocalDateTime.now();
        }
        if (codeLines == null) {
            codeLines = 0;
        }
    }
}

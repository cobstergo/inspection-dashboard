package com.inspectstats.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Inspection generation record entity, maps to {@code inspect_generation_records} table.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InspectGenerationRecord {

    /** 自增主键，由数据库生成 */
    private Long id;

    /** 跟踪号，服务端生成（{@code trk-yyyyMMdd-xxxxxxxx}），全局唯一，对外作为上报回执标识 */
    private String trackId;

    /** 巡检项 ID，地端上报的检查项标识 */
    private String inspectId;

    /** 客户端请求 ID，唯一约束列，也是幂等去重的依据 */
    private String requestId;

    /** 上报人工号 */
    private String userId;

    /** 上报人姓名；当前上报报文不携带该字段，落库为 null */
    private String userName;

    /** 所属团队；当前上报报文不携带该字段，落库为 null */
    private String team;

    /** 所属部门；表中为 NOT NULL，报文未提供时由服务写入占位值 {@code 未知} */
    private String department;
    /** 所属 PDU；表中为 NOT NULL，缺省同 {@link #department} 写占位值 {@code 未知} */
    private String pdu;

    /** 巡检类型编码，取值应对应 inspect_types 字典表的 type_code */
    private String inspectType;

    /** 巡检目标，通常是主机名或 IP */
    private String inspectTarget;

    /** 巡检目标的可读名称，可为 null */
    private String targetFriendlyName;

    /** 检查分类（大类），如 infrastructure / application / database，用于分类统计 */
    private String category;

    /** OMRP 实例地址，按原值存储、不做归一化，实例维度统计以其分组 */
    private String omrpAddress;

    /** 责任田 / 责任人标识 */
    private String responsibilityArea;

    /** 巡检参数字典，以手工序列化的 JSON 对象字符串落库；无参数时为 null */
    private String parameters;
    /** 使用的巡检模板名称 */
    private String templateName;

    /** 模板版本号 */
    private String templateVersion;

    /** 地端 CLI 版本号，用于排查版本兼容问题 */
    private String cliVersion;

    /** 上报客户端标识，取自请求头 {@code X-Client-ID}，缺失时退化为调用方 IP */
    private String clientId;

    /** 采集源 IP */
    private String sourceIp;

    /** 采集主机名 */
    private String hostname;

    /** 本次生成的代码行数，非负；报文缺失时服务端补 0 */
    private Integer codeLines;

    /** 地端生成时间（业务时间），由报文 generated_at 解析而来 */
    private LocalDateTime generatedAt;

    /** 服务端落库时间，由服务端在写入前设置，不取客户端时间 */
    private LocalDateTime recordedAt;
}

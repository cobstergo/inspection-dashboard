package com.inspectstats.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * On-prem client entity, maps to {@code clients} table.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Client {

    /** 自增主键，由数据库生成 */
    private Long id;

    /** 客户端唯一标识，唯一约束列，上报时通过请求头 X-Client-ID 传入 */
    private String clientId;

    /** 客户端名称，便于人工识别是哪台地端 */
    private String clientName;

    /** 明文 API 令牌；仅用于下发或首次展示，校验时一律以 tokenHash 为准 */
    private String apiToken;

    /** 令牌哈希值，建索引用于校验查询，避免以明文令牌检索 */
    private String tokenHash;

    /** 客户端状态，默认 {@code active}；非 active 的客户端应拒绝其上报 */
    private String status;

    /** 归属用户工号，用于按人管理客户端；可为 null 表示未指定负责人 */
    private String ownerUserId;

    /** 备注说明 */
    private String description;

    /** 最近一次上报时间，由服务端在收到上报后刷新 */
    private LocalDateTime lastSeenAt;

    /** 记录创建时间 */
    private LocalDateTime createdAt;

    /** 记录更新时间，随 lastSeenAt 一起刷新 */
    private LocalDateTime updatedAt;
}

package com.inspectstats.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 地端客户端实体，对应 {@code clients} 表。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Client {

    private Long id;
    private String clientId;
    private String clientName;
    private String apiToken;
    private String tokenHash;
    private String status;
    private String ownerUserId;
    private String description;
    private LocalDateTime lastSeenAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

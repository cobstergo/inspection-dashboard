package com.inspectstats.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Token acquisition response.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TokenResponse {

    /** 访问令牌字符串 */
    @JsonProperty("access_token")
    private String accessToken;

    /** 令牌有效期（秒），相对签发时刻计算 */
    @JsonProperty("expires_in")
    private long expiresIn;

    /** 令牌类型，用于拼接 Authorization 请求头（通常为 Bearer） */
    @JsonProperty("token_type")
    private String tokenType;
}

package com.inspectstats.controller;

import com.inspectstats.common.ApiResponse;
import com.inspectstats.dto.TokenResponse;
import com.inspectstats.entity.Client;
import com.inspectstats.repository.ClientRepository;
import com.inspectstats.security.TokenProvider;
import org.springframework.web.bind.annotation.*;

import java.util.Base64;
import java.util.Map;

/**
 * 认证控制器。
 *
 * <p>提供 Token 获取接口：POST /api/v1/auth/token</p>
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final TokenProvider tokenProvider;
    private final ClientRepository clientRepository;

    public AuthController(TokenProvider tokenProvider, ClientRepository clientRepository) {
        this.tokenProvider = tokenProvider;
        this.clientRepository = clientRepository;
    }

    /**
     * 获取 API Token（Basic 认证）。
     * <p>Authorization: Basic base64(client_id:api_key)</p>
     */
    @PostMapping("/token")
    public ApiResponse<?> getToken(@RequestHeader("Authorization") String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Basic ")) {
            return ApiResponse.fail(1002, "认证失败: 需要 Basic 认证");
        }

        try {
            String base64Credentials = authHeader.substring(6).trim();
            String credentials = new String(Base64.getDecoder().decode(base64Credentials));
            String[] parts = credentials.split(":", 2);
            if (parts.length != 2) {
                return ApiResponse.fail(1002, "认证失败: Basic 认证格式错误");
            }

            String clientId = parts[0];
            String apiKey = parts[1];

            // 查找客户端
            Client client = clientRepository.findByClientId(clientId).orElse(null);
            if (client == null) {
                return ApiResponse.fail(1003, "客户端未注册: " + clientId);
            }
            if (!"active".equals(client.getStatus())) {
                return ApiResponse.fail(1002, "认证失败: 客户端已禁用");
            }

            // 验证 API Key（简化版：直接比较 token，生产环境应使用加密比较）
            // 实际应解密 client.apiToken 并比较
            String tokenHash = tokenProvider.hashToken(apiKey);
            if (!tokenHash.equals(client.getTokenHash())) {
                return ApiResponse.fail(1002, "认证失败: API Key 无效");
            }

            // 生成 Token
            String accessToken = tokenProvider.generateToken(clientId);
            long expiresIn = 86400;

            return ApiResponse.ok(new TokenResponse(accessToken, expiresIn, "Bearer"));

        } catch (IllegalArgumentException e) {
            return ApiResponse.fail(1002, "认证失败: Base64 解码错误");
        }
    }
}

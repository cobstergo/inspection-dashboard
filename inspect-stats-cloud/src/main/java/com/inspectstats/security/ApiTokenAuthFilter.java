package com.inspectstats.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.cache.AuthCache;
import com.inspectstats.common.ApiResponse;
import com.inspectstats.entity.Client;
import com.inspectstats.exception.BusinessException;
import com.inspectstats.mapper.ClientMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

/**
 * API Token 认证过滤器。
 */
public class ApiTokenAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ApiTokenAuthFilter.class);

    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/v1/auth/", "/actuator/", "/error"
    );

    private final TokenProvider tokenProvider;
    private final AuthCache authCache;
    private final ClientMapper clientMapper;
    private final ObjectMapper objectMapper;

    public ApiTokenAuthFilter(TokenProvider tokenProvider, AuthCache authCache,
                              ClientMapper clientMapper, ObjectMapper objectMapper) {
        this.tokenProvider = tokenProvider;
        this.authCache = authCache;
        this.clientMapper = clientMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {

        String path = request.getRequestURI();
        if (PUBLIC_PATHS.stream().anyMatch(path::startsWith)) {
            chain.doFilter(request, response);
            return;
        }

        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            writeError(response, 1002, "认证失败: 缺少 Authorization 头");
            return;
        }
        String rawToken = authHeader.substring(7).trim();

        TokenProvider.TokenResult tokenResult = tokenProvider.verifyToken(rawToken);
        if (tokenResult == null) {
            writeError(response, 1002, "认证失败: Token 无效或已过期");
            return;
        }

        String clientId = tokenResult.clientId();
        String tokenHash = tokenProvider.hashToken(rawToken);

        // 1. 查认证缓存
        AuthCache.AuthResult cached = authCache.get(clientId, tokenHash);
        if (cached != null) {
            if (!cached.isValid()) {
                writeError(response, 1002, cached.getReason());
                return;
            }
            request.setAttribute("clientId", clientId);
            chain.doFilter(request, response);
            return;
        }

        // 2. 缓存未命中 → 回源 DB
        Client client = clientMapper.findByClientId(clientId);
        if (client == null) {
            authCache.put(clientId, tokenHash,
                    AuthCache.AuthResult.builder().valid(false).reason("客户端未注册").build());
            writeError(response, 1003, "客户端未注册: " + clientId);
            return;
        }

        if (!"active".equals(client.getStatus())) {
            authCache.put(clientId, tokenHash,
                    AuthCache.AuthResult.builder().valid(false).reason("客户端已禁用").build());
            writeError(response, 1002, "认证失败: 客户端已禁用");
            return;
        }

        // 更新最后活跃时间
        client.setLastSeenAt(LocalDateTime.now());
        clientMapper.updateLastSeen(client);

        // 3. 写入缓存
        authCache.put(clientId, tokenHash,
                AuthCache.AuthResult.builder()
                        .valid(true)
                        .clientId(clientId)
                        .clientName(client.getClientName())
                        .build());

        log.debug("客户端 {} 认证成功", clientId);
        request.setAttribute("clientId", clientId);
        chain.doFilter(request, response);
    }

    private void writeError(HttpServletResponse response, int code, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        ApiResponse<Void> error = ApiResponse.fail(code, message);
        response.getWriter().write(objectMapper.writeValueAsString(error));
    }
}

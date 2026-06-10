package com.inspectstats.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.cache.AuthCache;
import com.inspectstats.common.ApiResponse;
import com.inspectstats.entity.Client;
import com.inspectstats.exception.BusinessException;
import com.inspectstats.repository.ClientRepository;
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
 *
 * <p>从 Authorization: Bearer <token> 头中提取 Token，
 * 通过 {@link AuthCache} 缓存验证结果，未命中时回源 DB。</p>
 */
public class ApiTokenAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ApiTokenAuthFilter.class);

    /** 不需要认证的路径 */
    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/v1/auth/", "/actuator/", "/error"
    );

    private final TokenProvider tokenProvider;
    private final AuthCache authCache;
    private final ClientRepository clientRepository;
    private final ObjectMapper objectMapper;

    public ApiTokenAuthFilter(TokenProvider tokenProvider, AuthCache authCache,
                              ClientRepository clientRepository, ObjectMapper objectMapper) {
        this.tokenProvider = tokenProvider;
        this.authCache = authCache;
        this.clientRepository = clientRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {

        // 公开路径跳过认证
        String path = request.getRequestURI();
        if (PUBLIC_PATHS.stream().anyMatch(path::startsWith)) {
            chain.doFilter(request, response);
            return;
        }

        // 提取 Token
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            writeError(response, 1002, "认证失败: 缺少 Authorization 头");
            return;
        }
        String rawToken = authHeader.substring(7).trim();

        // 验证 Token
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
            // 缓存命中 → 认证通过，设置属性后继续
            request.setAttribute("clientId", clientId);
            chain.doFilter(request, response);
            return;
        }

        // 2. 缓存未命中 → 回源 DB
        Client client = clientRepository.findByClientId(clientId).orElse(null);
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
        clientRepository.save(client);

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

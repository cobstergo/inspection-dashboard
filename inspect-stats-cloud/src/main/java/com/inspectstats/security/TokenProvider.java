package com.inspectstats.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * API Token 生成和验证工具。
 * <p>使用 HMAC-SHA256 签名，格式：{clientId}.{expiresAt}.{random}.{signature}</p>
 * <p>不依赖 JWT 库，减少外部依赖。</p>
 */
@Component
public class TokenProvider {

    private final String secret;
    private final long expirationSeconds;
    private final SecureRandom random = new SecureRandom();

    public TokenProvider(
            @Value("${auth.token.secret}") String secret,
            @Value("${auth.token.expiration-seconds:86400}") long expirationSeconds) {
        this.secret = secret;
        this.expirationSeconds = expirationSeconds;
    }

    /**
     * 生成 API Token。
     *
     * @param clientId 客户端 ID
     * @return Base64 编码的 Token 字符串
     */
    public String generateToken(String clientId) {
        long expiresAt = Instant.now().getEpochSecond() + expirationSeconds;
        byte[] randomBytes = new byte[16];
        random.nextBytes(randomBytes);
        String randomPart = HexFormat.of().formatHex(randomBytes);

        String payload = clientId + "." + expiresAt + "." + randomPart;
        String signature = hmacSha256(payload, secret);

        String token = payload + "." + signature;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(token.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 验证并解析 Token。
     *
     * @param rawToken Base64 编码的 Token 字符串
     * @return 解析结果（clientId），验证失败返回 null
     */
    public TokenResult verifyToken(String rawToken) {
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(rawToken), StandardCharsets.UTF_8);
            int lastDot = decoded.lastIndexOf('.');
            if (lastDot <= 0) return null;

            String payload = decoded.substring(0, lastDot);
            String signature = decoded.substring(lastDot + 1);

            // 验证签名
            String expectedSig = hmacSha256(payload, secret);
            if (!MessageDigestEquals.constantTimeEquals(signature, expectedSig)) {
                return null;
            }

            // 解析 payload
            String[] parts = payload.split("\\.");
            if (parts.length != 3) return null;

            String clientId = parts[0];
            long expiresAt = Long.parseLong(parts[1]);

            // 检查过期
            if (Instant.now().getEpochSecond() > expiresAt) {
                return null;
            }

            return new TokenResult(clientId, expiresAt);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 计算 Token 的哈希值（用于缓存键）。
     */
    public String hashToken(String rawToken) {
        return hmacSha256(rawToken, "hash-salt-" + secret).substring(0, 16);
    }

    private static String hmacSha256(String data, String key) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec keySpec = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(keySpec);
            byte[] result = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(result);
        } catch (Exception e) {
            throw new RuntimeException("HMAC-SHA256 failed", e);
        }
    }

    /**
     * Token 验证结果。
     */
    public record TokenResult(String clientId, long expiresAt) {}

    /**
     * 常量时间字符串比较，防时序攻击。
     */
    private static class MessageDigestEquals {
        static boolean constantTimeEquals(String a, String b) {
            if (a.length() != b.length()) return false;
            int result = 0;
            for (int i = 0; i < a.length(); i++) {
                result |= a.charAt(i) ^ b.charAt(i);
            }
            return result == 0;
        }
    }
}

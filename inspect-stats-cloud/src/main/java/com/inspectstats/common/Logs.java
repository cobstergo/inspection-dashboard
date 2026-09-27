package com.inspectstats.common;

import java.util.Optional;

/**
 * 日志脱敏助手。
 *
 * <p>日志会被收集、转发、长期留存，现场运维也经常直接把日志贴进工单，
 * 因此**不能把凭据原样写进去**。本类只做最小必要的脱敏，用于日志与错误信息，
 * 绝不用于落库值 —— 落库要保留原值，这是留痕要求。</p>
 *
 * <p>典型场景是上报报文里的 OMRP 链接：它可能形如
 * {@code http://user:password@10.0.1.50:8080/omrp}，直接打印就把口令写进日志了。</p>
 */
public final class Logs {

    /** 掩码占位符 */
    private static final String MASK = "***";

    private Logs() {}

    /**
     * 隐去 URL 里的 userinfo（用户名与口令）。
     *
     * <p>只动 {@code scheme://} 与第一个 {@code @} 之间的部分，其余（主机、端口、路径、查询串）
     * 原样保留 —— 排查问题时这些才是有用信息。没有 userinfo 时原样返回。</p>
     *
     * @param url 待打印的 URL，可为 null / 空白
     * @return 脱敏后的文本；入参为空时返回空串，便于直接拼进日志
     */
    public static String maskUrl(String url) {
        return Texts.trimmed(url)
                .map(text -> {
                    int schemeEnd = text.indexOf("://");
                    int at = text.indexOf('@');
                    if (schemeEnd < 0 || at < 0 || at < schemeEnd) {
                        return text;
                    }
                    return text.substring(0, schemeEnd + 3) + MASK + text.substring(at);
                })
                .orElse("");
    }

    /**
     * 隐去长标识（令牌、请求 ID）的中间部分，保留首尾各 4 位便于对账。
     *
     * <p>长度不足以区分时整体打码，避免「脱敏后反而泄露全部内容」。</p>
     *
     * @param token 待打印的标识，可为 null / 空白
     * @return 脱敏后的文本；入参为空时返回空串
     */
    public static String maskToken(String token) {
        return Texts.trimmed(token)
                .map(text -> {
                    if (text.length() <= 12) {
                        return MASK;
                    }
                    return text.substring(0, 4) + MASK + text.substring(text.length() - 4);
                })
                .orElse("");
    }

    /**
     * 只保留邮箱的域名部分，隐去用户名。
     *
     * @param email 待打印的邮箱，可为 null / 空白
     * @return 形如 {@code ***@example.com}；没有 {@code @} 时按 {@link #maskToken} 处理
     */
    public static String maskEmail(String email) {
        return Texts.trimmed(email)
                .map(text -> {
                    int at = text.indexOf('@');
                    return at < 0 ? maskToken(text) : MASK + text.substring(at);
                })
                .orElse("");
    }

    /**
     * 仅用于测试与排查的调试输出：给 null 一个可读的占位。
     *
     * @param value 任意值，可为 null
     * @return 值的字符串形式；null 时返回 {@code <null>}
     */
    public static String orNull(Object value) {
        return Optional.ofNullable(value).map(Object::toString).orElse("<null>");
    }
}

package com.inspectstats.exception;

import lombok.Getter;

/**
 * 业务异常，携带错误码。
 * <p>错误码定义与设计文档 5.2.1 完全一致：</p>
 * <ul>
 *   <li>1001 - 缺少必填参数</li>
 *   <li>1002 - 认证失败</li>
 *   <li>1003 - 客户端未注册</li>
 *   <li>1004 - 请求已重复（幂等）</li>
 *   <li>2001 - 巡检类型不合法</li>
 *   <li>5000 - 服务端内部错误</li>
 * </ul>
 */
@Getter
public class BusinessException extends RuntimeException {

    /** 错误码 */
    private final int code;

    /**
     * @param code    错误码
     * @param message 错误信息
     */
    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    /**
     * @param code    错误码
     * @param message 错误信息
     * @param cause   原始异常
     */
    public BusinessException(int code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    // ---- 预定义工厂方法 ----

    public static BusinessException missingParam(String param) {
        return new BusinessException(1001, "缺少必填参数: " + param);
    }

    public static BusinessException authFailed(String reason) {
        return new BusinessException(1002, "认证失败: " + reason);
    }

    public static BusinessException clientNotRegistered(String clientId) {
        return new BusinessException(1003, "客户端未注册: " + clientId);
    }

    public static BusinessException duplicateRequest(String requestId) {
        return new BusinessException(1004, "请求已重复（幂等）: " + requestId);
    }

    public static BusinessException invalidType(String type) {
        return new BusinessException(2001, "巡检类型不合法: " + type);
    }

    public static BusinessException rateLimited(String clientId) {
        return new BusinessException(429, "请求频率超限: " + clientId);
    }

    public static BusinessException internalError(String detail) {
        return new BusinessException(5000, "服务端内部错误: " + detail);
    }
}

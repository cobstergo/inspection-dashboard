package com.inspectstats.exception;

import lombok.Getter;

/**
 * 业务异常，携带错误码。
 */
@Getter
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public BusinessException(int code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public static BusinessException missingParam(String param) {
        return new BusinessException(1001, "缺少必填参数: " + param);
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

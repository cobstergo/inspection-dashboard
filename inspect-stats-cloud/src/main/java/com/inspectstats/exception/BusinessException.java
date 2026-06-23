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

    /**
     * 缺少必填参数。
     *
     * @param param 参数名
     * @return 异常实例
     */
    public static BusinessException missingParam(String param) {
        return new BusinessException(1001, "缺少必填参数: " + param);
    }

    /**
     * 重复请求。
     *
     * @param requestId 请求 ID
     * @return 异常实例
     */
    public static BusinessException duplicateRequest(String requestId) {
        return new BusinessException(1004, "请求已重复（幂等）: " + requestId);
    }

    /**
     * 无效的巡检类型。
     *
     * @param type 类型编码
     * @return 异常实例
     */
    public static BusinessException invalidType(String type) {
        return new BusinessException(2001, "巡检类型不合法: " + type);
    }

    /**
     * 触发限流。
     *
     * @param clientId 客户端标识
     * @return 异常实例
     */
    public static BusinessException rateLimited(String clientId) {
        return new BusinessException(429, "请求频率超限: " + clientId);
    }

    /**
     * 内部错误。
     *
     * @param detail 错误详情
     * @return 异常实例
     */
    public static BusinessException internalError(String detail) {
        return new BusinessException(5000, "服务端内部错误: " + detail);
    }
}

package com.inspectstats.exception;

import com.inspectstats.common.ErrorCodes;

import lombok.Getter;

/**
 * Business exception with error code.
 */
@Getter
public class BusinessException extends RuntimeException {

    /** 错误码；由 {@code GlobalExceptionHandler} 原样放进响应体的 {@code code} 字段 */
    private final int code;

    /**
     * Creates a business exception.
     *
     * @param code    error code returned to the caller; the codes already in use are
     *                listed in {@code GlobalExceptionHandler} (1001 bad request,
     *                1004 duplicate request, 2001 invalid type, 5000 internal error)
     * @param message error message, surfaced verbatim in the response envelope
     */
    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    /**
     * Creates a business exception with a root cause.
     *
     * @param code    error code returned to the caller
     * @param message error message, surfaced verbatim in the response envelope
     * @param cause   underlying failure; kept for logging, never exposed to the caller
     */
    public BusinessException(int code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    /**
     * Missing required parameter.
     *
     * @param param parameter name
     * @return exception instance
     */
    public static BusinessException missingParam(String param) {
        return new BusinessException(ErrorCodes.BAD_REQUEST, "Missing required parameter: " + param);
    }

    /**
     * Duplicate request.
     *
     * @param requestId request ID
     * @return exception instance
     */
    public static BusinessException duplicateRequest(String requestId) {
        return new BusinessException(ErrorCodes.DUPLICATE_REQUEST, "Duplicate request (idempotent): " + requestId);
    }

    /**
     * Invalid inspection type.
     *
     * @param type type code
     * @return exception instance
     */
    public static BusinessException invalidType(String type) {
        return new BusinessException(ErrorCodes.QUERY_REJECTED, "Invalid inspection type: " + type);
    }

    /**
     * Rate limit triggered.
     *
     * @param clientId client identifier
     * @return exception instance
     */
    public static BusinessException rateLimited(String clientId) {
        return new BusinessException(ErrorCodes.TOO_MANY_REQUESTS, "Rate limit exceeded: " + clientId);
    }

    /**
     * Internal error.
     *
     * @param detail error detail
     * @return exception instance
     */
    public static BusinessException internalError(String detail) {
        return new BusinessException(ErrorCodes.INTERNAL_ERROR, "Internal server error: " + detail);
    }
}

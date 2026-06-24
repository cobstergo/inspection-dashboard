package com.inspectstats.exception;

import lombok.Getter;

/**
 * Business exception with error code.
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
     * Missing required parameter.
     *
     * @param param parameter name
     * @return exception instance
     */
    public static BusinessException missingParam(String param) {
        return new BusinessException(1001, "Missing required parameter: " + param);
    }

    /**
     * Duplicate request.
     *
     * @param requestId request ID
     * @return exception instance
     */
    public static BusinessException duplicateRequest(String requestId) {
        return new BusinessException(1004, "Duplicate request (idempotent): " + requestId);
    }

    /**
     * Invalid inspection type.
     *
     * @param type type code
     * @return exception instance
     */
    public static BusinessException invalidType(String type) {
        return new BusinessException(2001, "Invalid inspection type: " + type);
    }

    /**
     * Rate limit triggered.
     *
     * @param clientId client identifier
     * @return exception instance
     */
    public static BusinessException rateLimited(String clientId) {
        return new BusinessException(429, "Rate limit exceeded: " + clientId);
    }

    /**
     * Internal error.
     *
     * @param detail error detail
     * @return exception instance
     */
    public static BusinessException internalError(String detail) {
        return new BusinessException(5000, "Internal server error: " + detail);
    }
}

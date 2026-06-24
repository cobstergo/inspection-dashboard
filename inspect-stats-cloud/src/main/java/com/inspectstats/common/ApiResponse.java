package com.inspectstats.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Unified API response wrapper.
 * <p>All endpoints use this envelope to ensure consistent response format.</p>
 *
 * @param <T> response data type
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    /** Status code: 0=success, non-zero=failure */
    private int code;

    /** Human-readable message */
    private String message;

    /** Response payload */
    private T data;

    /**
     * Success response with no data.
     */
    public static <T> ApiResponse<T> ok() {
        return new ApiResponse<>(0, "ok", null);
    }

    /**
     * Success response with data.
     *
     * @param data response payload
     */
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(0, "ok", data);
    }

    /**
     * Success response with custom message and data.
     *
     * @param message custom success message
     * @param data    response payload
     */
    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(0, message, data);
    }

    /**
     * Failure response.
     *
     * @param code    error code
     * @param message error message
     */
    public static <T> ApiResponse<T> fail(int code, String message) {
        return new ApiResponse<>(code, message, null);
    }

    /**
     * Failure response with data.
     *
     * @param code    error code
     * @param message error message
     * @param data    error details
     */
    public static <T> ApiResponse<T> fail(int code, String message, T data) {
        return new ApiResponse<>(code, message, data);
    }
}

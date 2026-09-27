package com.inspectstats.exception;

import com.inspectstats.common.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Optional;

/**
 * Global exception handler.
 * <p>Catches all exceptions and returns standard  {@link ApiResponse} format.</p>
 */
@RestControllerAdvice
/**
 * Global exception handler.
 *
 * <p>Converts all exception types to standard ApiResponse format.</p>
 */
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Business exception.
     */
    /**
     * Handle business exception.
     *
     * @param e business exception
     * @return response with error code and message
     */
    @ExceptionHandler(BusinessException.class)
    public ApiResponse<Void> handleBusiness(BusinessException e) {
        log.warn("Business exception code={}: {}", e.getCode(), e.getMessage());
        return ApiResponse.fail(e.getCode(), e.getMessage());
    }

    /**
     * Parameter validation failed.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleValidation(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .reduce((a, b) -> a + "; " + b)
                .orElse("Validation failed");
        return ApiResponse.fail(1001, msg);
    }

    /**
     * Missing request parameter.
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleMissingParam(MissingServletRequestParameterException e) {
        return ApiResponse.fail(1001, "Missing required parameter: " + e.getParameterName());
    }

    /**
     * Request body not readable.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleNotReadable(HttpMessageNotReadableException e) {
        return ApiResponse.fail(1001, "Malformed request body");
    }

    /**
     * Database unique constraint violation (idempotency fallback).
     *
     * @param e duplicate key exception; the cause message may be null on some drivers
     * @return 1004 when a known unique key was hit, 5000 otherwise
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ApiResponse<Void> handleDuplicateKey(DuplicateKeyException e) {
        Optional<String> cause = Optional.ofNullable(e.getMostSpecificCause().getMessage());
        if (cause.filter(msg -> msg.contains("uk_request_id")).isPresent()) {
            return ApiResponse.fail(1004, "Duplicate request (idempotent)");
        }
        if (cause.filter(msg -> msg.contains("uk_track_id")).isPresent()) {
            return ApiResponse.fail(1004, "Duplicate track ID");
        }
        log.error("Data integrity error", e);
        return ApiResponse.fail(5000, "Data operation error");
    }

    /**
     * Invalid request parameter (e.g. bad date format, unsupported range or sort key).
     */
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleIllegalArgument(IllegalArgumentException e) {
        log.warn("Invalid argument: {}", e.getMessage());
        return ApiResponse.fail(1001, e.getMessage());
    }

    /**
     * Unknown exception.
     */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleUnknown(Exception e) {
        log.error("Unknown error", e);
        return ApiResponse.fail(5000, "Internal server error");
    }
}

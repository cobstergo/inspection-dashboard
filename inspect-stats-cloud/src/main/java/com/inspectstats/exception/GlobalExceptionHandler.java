package com.inspectstats.exception;

import java.util.Optional;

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

import com.inspectstats.common.ApiResponse;
import com.inspectstats.common.ErrorCodes;

/**
 * Global exception handler.
 *
 * <p>Converts every exception type into the standard {@link ApiResponse} envelope, so
 * controllers never have to build an error response themselves.</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Handle business exception.
     *
     * @param e business exception, carrying the error code to return
     * @return response with the exception's own code and message
     */
    @ExceptionHandler(BusinessException.class)
    public ApiResponse<Void> handleBusiness(BusinessException e) {
        log.warn("Business exception code={}: {}", e.getCode(), e.getMessage());
        return ApiResponse.fail(e.getCode(), e.getMessage());
    }

    /**
     * Handle bean-validation failure on a request body.
     *
     * @param e validation failure; every field error is concatenated into one message
     * @return 1001 with {@code field: reason} pairs, or {@code Validation failed} when
     *         no field error is reported
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleValidation(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .reduce((a, b) -> a + "; " + b)
                .orElse("Validation failed");
        return ApiResponse.fail(ErrorCodes.BAD_REQUEST, msg);
    }

    /**
     * Handle a missing required request parameter.
     *
     * @param e missing-parameter failure, e.g. {@code ?range=} omitted for a required query param
     * @return 1001 naming the missing parameter
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleMissingParam(MissingServletRequestParameterException e) {
        return ApiResponse.fail(ErrorCodes.BAD_REQUEST, "Missing required parameter: " + e.getParameterName());
    }

    /**
     * Handle an unreadable request body.
     *
     * @param e parse failure, e.g. malformed JSON or a type mismatch on a field
     * @return 1001 with a fixed message; the parser detail is deliberately not echoed back
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleNotReadable(HttpMessageNotReadableException e) {
        return ApiResponse.fail(ErrorCodes.BAD_REQUEST, "Malformed request body");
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
            return ApiResponse.fail(ErrorCodes.DUPLICATE_REQUEST, "Duplicate request (idempotent)");
        }
        if (cause.filter(msg -> msg.contains("uk_track_id")).isPresent()) {
            return ApiResponse.fail(ErrorCodes.DUPLICATE_REQUEST, "Duplicate track ID");
        }
        log.error("Data integrity error", e);
        return ApiResponse.fail(ErrorCodes.INTERNAL_ERROR, "Data operation error");
    }

    /**
     * Handle an invalid request parameter (bad date format, unsupported range or sort key).
     *
     * @param e exception whose message already names the offending value, e.g.
     *          {@code Unsupported sort_by: 'oops'}
     * @return 1001 echoing the validation message
     */
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleIllegalArgument(IllegalArgumentException e) {
        log.warn("Invalid argument: {}", e.getMessage());
        return ApiResponse.fail(ErrorCodes.BAD_REQUEST, e.getMessage());
    }

    /**
     * Handle any exception not covered above.
     *
     * <p>The stack trace goes to the log only; the caller gets a generic message so that
     * internal details are never leaked through the API.</p>
     *
     * @param e the unexpected failure
     * @return 5000 with a fixed message, while the request is answered with HTTP 500
     */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleUnknown(Exception e) {
        log.error("Unknown error", e);
        return ApiResponse.fail(ErrorCodes.INTERNAL_ERROR, "Internal server error");
    }
}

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

/**
 * 全局异常处理器。
 * <p>统一拦截所有异常，返回标准 {@link ApiResponse} 格式。</p>
 */
@RestControllerAdvice
/**
 * 全局异常处理器。
 *
 * <p>统一将各类异常转换为标准 ApiResponse 格式。</p>
 */
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 业务异常。
     */
    /**
     * 处理业务异常。
     *
     * @param e 业务异常
     * @return 包含错误码和错误信息的响应
     */
    @ExceptionHandler(BusinessException.class)
    public ApiResponse<Void> handleBusiness(BusinessException e) {
        log.warn("Business exception code={}: {}", e.getCode(), e.getMessage());
        return ApiResponse.fail(e.getCode(), e.getMessage());
    }

    /**
     * 参数校验失败。
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleValidation(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .reduce((a, b) -> a + "; " + b)
                .orElse("参数校验失败");
        return ApiResponse.fail(1001, msg);
    }

    /**
     * 缺少请求参数。
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleMissingParam(MissingServletRequestParameterException e) {
        return ApiResponse.fail(1001, "Missing required parameter: " + e.getParameterName());
    }

    /**
     * 请求体不可读。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleNotReadable(HttpMessageNotReadableException e) {
        return ApiResponse.fail(1001, "Malformed request body");
    }

    /**
     * 数据库唯一约束冲突（幂等兜底）。
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ApiResponse<Void> handleDuplicateKey(DuplicateKeyException e) {
        String msg = e.getMostSpecificCause().getMessage();
        if (msg != null && msg.contains("uk_request_id")) {
            return ApiResponse.fail(1004, "Duplicate request (idempotent)");
        }
        if (msg != null && msg.contains("uk_track_id")) {
            return ApiResponse.fail(1004, "Duplicate track ID");
        }
        log.error("Data integrity error", e);
        return ApiResponse.fail(5000, "Data operation error");
    }

    /**
     * 未知异常。
     */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleUnknown(Exception e) {
        log.error("Unknown error", e);
        return ApiResponse.fail(5000, "Internal server error");
    }
}

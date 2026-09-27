package com.inspectstats.common;

/**
 * 统一错误码。
 *
 * <p>响应信封 {@code ApiResponse.code} 的取值集中在这里，避免同一个数字在控制器、
 * 异常处理器、业务异常工厂里各写一遍 —— 那种写法一旦要改口径（比如把 1001 拆成
 * 「参数缺失」与「参数非法」两个码），就得全仓库找字面量。</p>
 *
 * <p>约定：</p>
 * <ul>
 *   <li>{@code 0} 表示成功（见 {@link ApiResponse#ok()}），不在此列出；</li>
 *   <li>1xxx 客户端问题，2xxx 请求内容问题，4xx/5xxx 与 HTTP 语义对齐。</li>
 * </ul>
 */
public final class ErrorCodes {

    /** 请求不合法：参数缺失、取值越界、报文格式错误。 */
    public static final int BAD_REQUEST = 1001;

    /** 幂等命中：同一 {@code X-Request-ID} 重复提交，本次未写入新记录。 */
    public static final int DUPLICATE_REQUEST = 1004;

    /** SQL 查询被安全校验拒绝（非 SELECT、含危险关键字、多语句等）。 */
    public static final int QUERY_REJECTED = 2001;

    /** 触发限流，调用方应退避后重试。 */
    public static final int TOO_MANY_REQUESTS = 429;

    /** 服务端内部错误：细节只进日志，不回传调用方。 */
    public static final int INTERNAL_ERROR = 5000;

    private ErrorCodes() {}
}

package com.inspectstats.config;

import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.inspectstats.common.ErrorCodes;
import com.inspectstats.common.RateLimiter;
import com.inspectstats.common.Texts;

/**
 * 上报接口的入口防护与日志关联配置。
 *
 * <p>只对上报路径生效（{@code /api/v1/inspect/**}），看板查询接口不受限流影响 ——
 * 看板是人在用，突发的只会是设备。</p>
 *
 * <p>做了两件事：</p>
 * <ol>
 *   <li><b>限流</b>：按 {@code X-Client-ID}（缺省回退调用方 IP）在固定窗口内计数，
 *       超限直接返回 429 + 统一信封，不进入业务逻辑；</li>
 *   <li><b>日志关联</b>：把 {@code requestId} / {@code clientId} 放进 MDC，
 *       这样一条上报从「收到」到「落库」再到后续异步任务的日志可以串起来排查。
 *       报文里的 OMRP 链接等敏感字段仍走 {@code Logs} 脱敏。</li>
 * </ol>
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    /** 受保护的路径前缀 */
    private static final String INGEST_PATH_PATTERN = "/api/v1/inspect/**";

    private final int rateLimit;
    private final RateLimiter rateLimiter;

    /**
     * 构造配置。
     *
     * @param rateLimit        每个窗口允许的上报请求数；{@code <=0} 表示关闭限流
     * @param rateWindowMillis 限流窗口长度（毫秒），仅用于构造 {@link RateLimiter}
     */
    public WebConfig(
            @Value("${inspect.rate-limit.requests-per-window:600}") int rateLimit,
            @Value("${inspect.rate-limit.window-millis:60000}") long rateWindowMillis) {
        this.rateLimit = rateLimit;
        this.rateLimiter = new RateLimiter(Math.max(1, rateLimit), rateWindowMillis);
    }

    /**
     * 注册上报路径的拦截器。
     *
     * @param registry 拦截器注册表
     */
    @Override
    public void addInterceptors(@NonNull InterceptorRegistry registry) {
        registry.addInterceptor(new IngestGuardInterceptor()).addPathPatterns(INGEST_PATH_PATTERN);
    }

    /**
     * 上报入口的防护拦截器：先记日志上下文，再限流。
     */
    private final class IngestGuardInterceptor implements HandlerInterceptor {

        /**
         * 请求进入业务逻辑之前执行。
         *
         * @param request  当前请求
         * @param response 当前响应
         * @param handler  目标处理器
         * @return true 放行；false 表示已写出 429 响应，不再进入业务逻辑
         * @throws java.io.IOException 写响应体失败时抛出
         */
        @Override
        public boolean preHandle(
                @NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull Object handler)
                throws java.io.IOException {
            String requestId = Texts.trimmed(request.getHeader("X-Request-ID")).orElse("-");
            String clientId = Texts.trimmed(request.getHeader("X-Client-ID"))
                    .orElseGet(() -> Texts.trimmed(request.getRemoteAddr()).orElse("unknown"));

            MDC.put("requestId", requestId);
            MDC.put("clientId", clientId);

            if (rateLimit <= 0 || rateLimiter.tryAcquire(clientId)) {
                return true;
            }

            response.setStatus(ErrorCodes.TOO_MANY_REQUESTS);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter()
                    .write("{\"code\":" + ErrorCodes.TOO_MANY_REQUESTS
                            + ",\"message\":\"Rate limit exceeded, retry later\"}");
            return false;
        }

        /**
         * 请求结束后清理日志上下文。
         *
         * <p>线程会被复用，不清理会把上一条请求的 requestId 带到下一条日志里 ——
         * 那比没有关联信息更糟。</p>
         *
         * @param request  当前请求
         * @param response 当前响应
         * @param handler  目标处理器
         * @param ex       处理过程中抛出的异常，正常结束时为 null
         */
        @Override
        public void afterCompletion(
                @NonNull HttpServletRequest request,
                @NonNull HttpServletResponse response,
                @NonNull Object handler,
                Exception ex) {
            MDC.remove("requestId");
            MDC.remove("clientId");
        }
    }
}

package com.inspectstats.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.BasicMDCAdapter;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.LoggingEvent;

/**
 * {@link JsonLogLayout} 的格式测试。
 *
 * <p>结构化日志最怕两件事：<b>产出非法 JSON</b>（整批日志解析失败，采集平台直接丢弃）
 * 与<b>字段丢失</b>（关联不上请求）。这里把转义与字段都钉住。</p>
 */
class JsonLogLayoutTest {

    /**
     * 构造一条日志事件。
     *
     * <p>必须挂在真实的 {@link LoggerContext} 上：事件取 MDC 时要通过它，
     * 用无参构造出来的事件会在这里抛 NPE。</p>
     */
    private static ILoggingEvent event(String loggerName, Level level, String message, Map<String, String> mdc) {
        LoggerContext context = new LoggerContext();
        // MDC 适配器必须显式装上：事件取 MDC 时会通过它，
        // 没装的话 getMDCPropertyMap() 直接抛 NPE（生产环境由 Logback 初始化时装配）
        context.setMDCAdapter(new BasicMDCAdapter());
        Logger logger = context.getLogger(loggerName);
        LoggingEvent event = new LoggingEvent("fqcn", logger, level, message, null, null);
        event.setTimeStamp(1_756_000_000_000L);
        event.setThreadName("http-nio-8080-exec-1");
        if (mdc != null) {
            event.setMDCPropertyMap(mdc);
        }
        return event;
    }

    private static String layout(ILoggingEvent event) {
        JsonLogLayout layout = new JsonLogLayout();
        layout.setContext(new LoggerContext());
        layout.start();
        return layout.doLayout(event).trim();
    }

    @Test
    @DisplayName("输出单行合法 JSON，含时间/级别/logger/线程/MDC/消息")
    void shouldEmitStructuredLine() {
        String line = layout(event(
                "com.inspectstats.service.InspectIngestService",
                Level.INFO,
                "Report ingested: itemId=INS-WL-0012",
                Map.of("requestId", "req-1", "clientId", "device-a")));

        assertTrue(line.startsWith("{") && line.endsWith("}"), line);
        assertTrue(line.contains("\"level\":\"INFO\""), line);
        assertTrue(line.contains("\"requestId\":\"req-1\""), line);
        assertTrue(line.contains("\"clientId\":\"device-a\""), line);
        assertTrue(line.contains("\"message\":\"Report ingested: itemId=INS-WL-0012\""), line);
        assertTrue(line.contains("\"logger\":\"c.i.s.InspectIngestService\""), line);
        assertTrue(line.contains("\"time\":\"2025-08-24T"), line);
        assertFalse(line.contains("\n"), "必须是一行一条，不能有裸换行");
    }

    @Test
    @DisplayName("quote/反斜杠/换行/制表符都转义，产出仍是合法 JSON")
    void shouldEscapeUnsafeCharacters() {
        String line = layout(event(
                "com.inspectstats.SomeService", Level.WARN, "bad value: \"quoted\" \\ backslash\nnewline\ttab", null));

        assertTrue(line.contains("\\\"quoted\\\""), line);
        assertTrue(line.contains("\\\\"), line);
        assertTrue(line.contains("\\n"), line);
        assertTrue(line.contains("\\t"), line);
        assertFalse(line.contains("newline\n"), "正文里的换行必须被转义");
    }

    @Test
    @DisplayName("MDC 缺省时字段为 null，而不是省略 —— 日志平台要能建固定索引")
    void shouldKeepMissingMdcAsNull() {
        String line = layout(event("com.inspectstats.SomeService", Level.DEBUG, "no context", null));

        assertTrue(line.contains("\"requestId\":null"), line);
        assertTrue(line.contains("\"clientId\":null"), line);
    }

    @Test
    @DisplayName("长 logger 名缩写为 c.i.s.ClassName")
    void shouldAbbreviateLoggerName() {
        String line = layout(event("com.inspectstats.service.DataRetentionService", Level.INFO, "purged", null));

        assertTrue(line.contains("\"logger\":\"c.i.s.DataRetentionService\""), line);
        // 缩写不能把类名也缩掉
        assertEquals(true, line.contains("DataRetentionService"));
    }
}

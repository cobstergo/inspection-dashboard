package com.inspectstats.common;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.LayoutBase;

/**
 * 结构化（JSON）日志布局。
 *
 * <p>面向日志采集：现场部署往往把日志收进 ELK / Loki 之类的平台，纯文本行要靠正则才能取出
 * 「哪个设备、哪个请求、什么级别」；JSON 一行一条，字段直接可查。字段与文本格式保持一致，
 * 两种格式可以随时切换而不影响已有的检索习惯：</p>
 *
 * <pre>{"time":"2026-09-27T11:07:36.094Z","level":"INFO","logger":"c.i.s.InspectIngestService",
 * "thread":"http-nio-8080-exec-1","requestId":"rl2-190735","clientId":"rl-device-2",
 * "message":"Report ingested: ..."}</pre>
 *
 * <p><b>为什么自己写而不用 logstash-logback-encoder</b>：本服务刻意不引入多余依赖
 * （见 CLAUDE.md 的技术栈约定），而需要的字段就这几个。代价是只实现了日志平台真正用到的能力，
 * 没有 MDC 全量透传、没有堆栈结构化 —— 需要时再换库。</p>
 *
 * <p>启用方式（默认关闭，见 {@code logback-spring.xml}）：</p>
 *
 * <pre>java -jar app.jar --spring.profiles.active=default,json-logs</pre>
 */
public class JsonLogLayout extends LayoutBase<ILoggingEvent> {

    private static final DateTimeFormatter TS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    /** MDC 里要透传的字段：请求关联信息，缺省时输出 null 而不是省略，便于日志平台建索引 */
    private static final String[] MDC_KEYS = {"requestId", "clientId"};

    /**
     * 把一条日志事件格式化成单行 JSON。
     *
     * @param event 日志事件
     * @return 单行 JSON（UTF-8 编码），以换行结尾
     */
    @Override
    public String doLayout(ILoggingEvent event) {
        // MDC 可能取不到：事件未挂到带 MDCAdapter 的 LoggerContext 上时（例如某些测试场景），
        // getMDCPropertyMap() 会抛 NPE。日志格式器绝不能因为取不到上下文就炸掉整条日志。
        Map<String, String> mdc = Optional.ofNullable(event.getMDCPropertyMap()).orElseGet(Map::of);

        StringBuilder sb = new StringBuilder(256);
        sb.append('{');
        appendField(sb, "time", TS.format(Instant.ofEpochMilli(event.getTimeStamp())), true);
        appendField(sb, "level", event.getLevel().toString(), false);
        appendField(sb, "logger", abbreviate(event.getLoggerName()), false);
        appendField(sb, "thread", event.getThreadName(), false);
        for (String key : MDC_KEYS) {
            appendField(sb, key, mdc.get(key), false);
        }
        appendField(sb, "message", event.getFormattedMessage(), false);
        // 异常单独成字段：日志平台按 stack_trace 建索引，比塞进 message 更好过滤
        if (event.getThrowableProxy() != null) {
            appendField(sb, "exception", event.getThrowableProxy().getClassName(), false);
            appendField(sb, "stack_trace", throwableText(event), false);
        }
        sb.append('}');
        sb.append(System.lineSeparator());
        return sb.toString();
    }

    /**
     * 追加一个 JSON 字段。
     *
     * @param sb    输出缓冲
     * @param name  字段名
     * @param value 字段值；null 会输出 JSON 的 null
     * @param first 是否为第一个字段（决定是否需要前导逗号）
     */
    private void appendField(StringBuilder sb, String name, String value, boolean first) {
        if (!first) {
            sb.append(',');
        }
        sb.append('"').append(escape(name)).append("\":");
        if (value == null) {
            sb.append("null");
        } else {
            sb.append('"').append(escape(value)).append('"');
        }
    }

    /**
     * 取异常堆栈文本。
     *
     * @param event 日志事件
     * @return 堆栈字符串（可能为空）
     */
    private String throwableText(ILoggingEvent event) {
        return event.getThrowableProxy() == null
                ? null
                : event.getThrowableProxy().getMessage();
    }

    /**
     * 缩短 logger 名，只保留包名首字母与大写类名之外的最后一段。
     *
     * @param loggerName 完整 logger 名，可为 null
     * @return 形如 {@code c.i.s.InspectIngestService} 的短名
     */
    private String abbreviate(String loggerName) {
        if (loggerName == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder(loggerName.length());
        int lastDot = loggerName.lastIndexOf('.');
        for (int i = 0; i < lastDot; i++) {
            char c = loggerName.charAt(i);
            if (c == '.') {
                sb.append('.');
            } else if (i == 0 || loggerName.charAt(i - 1) == '.') {
                sb.append(c);
            }
        }
        return sb.length() == 0
                ? loggerName.substring(lastDot + 1)
                : sb.append(loggerName.substring(lastDot)).toString();
    }

    /**
     * 转义 JSON 字符串特殊字符。
     *
     * <p>日志内容来自业务数据（工号、巡检项名、OMRP 链接），出现引号或换行是常态 ——
     * 不转义会产出非法 JSON，整批日志解析失败，比格式化本身更糟。</p>
     *
     * @param value 原始文本，可为 null
     * @return 转义后的文本
     */
    private String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }
}

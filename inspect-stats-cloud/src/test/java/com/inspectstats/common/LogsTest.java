package com.inspectstats.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@link Logs} 的脱敏测试。
 *
 * <p>脱敏属于「一旦失效就会静默泄露」的逻辑：日志照常打印、功能照常工作，
 * 只有口令出现在日志里。因此这里把边界钉死。</p>
 */
class LogsTest {

    @Test
    @DisplayName("maskUrl：隐去 user:password@，保留主机与路径")
    void shouldMaskUrlCredentials() {
        assertEquals(
                "http://***@10.0.1.50:8080/omrp/inspect?id=1",
                Logs.maskUrl("http://admin:s3cret@10.0.1.50:8080/omrp/inspect?id=1"));
        assertEquals("http://***@host/path", Logs.maskUrl("http://user@host/path"));
    }

    @Test
    @DisplayName("maskUrl：没有凭据的链接原样保留（排查时要看主机和路径）")
    void shouldKeepPlainUrl() {
        assertEquals("https://omrp.example.com/insp/1", Logs.maskUrl("https://omrp.example.com/insp/1"));
        assertEquals("http://10.0.1.50:8080", Logs.maskUrl("http://10.0.1.50:8080"));
    }

    @Test
    @DisplayName("maskUrl：空值给空串，便于直接拼进日志")
    void shouldHandleBlankUrl() {
        assertEquals("", Logs.maskUrl(null));
        assertEquals("", Logs.maskUrl("   "));
    }

    @Test
    @DisplayName("maskToken：保留首尾四位，短标识整体打码")
    void shouldMaskToken() {
        assertEquals("abcd***wxyz", Logs.maskToken("abcdefghijklmnopwxyz"));
        // 太短就整体打码，否则「脱敏」等于把内容原样写出来
        assertEquals("***", Logs.maskToken("short"));
        assertEquals("***", Logs.maskToken("123456789012"));
        assertEquals("", Logs.maskToken(null));
    }

    @Test
    @DisplayName("maskEmail：只留域名")
    void shouldMaskEmail() {
        assertEquals("***@example.com", Logs.maskEmail("zhang.san@example.com"));
        assertTrue(Logs.maskEmail("not-an-email").startsWith("***")
                || Logs.maskEmail("not-an-email").isEmpty());
        assertFalse(Logs.maskEmail("zhang.san@example.com").contains("zhang.san"));
    }

    @Test
    @DisplayName("orNull：null 在日志里可读，不写成字符串 null")
    void shouldRenderNull() {
        assertEquals("<null>", Logs.orNull(null));
        assertEquals("42", Logs.orNull(42));
    }
}

package com.inspectstats.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.inspectstats.mapper.InspectIngestMapper;

/**
 * {@link DataRetentionService} 的行为测试。
 *
 * <p>删数据是不可逆操作，因此这里钉住三件事：<b>没开启就一条都不能删</b>、
 * 边界算的是 UTC 的「今天 - 保留天数」、配置写错时宁可报错也不静默全删。</p>
 */
class DataRetentionServiceTest {

    /** 用反射塞私有 @Value 字段太重，这里直接构造成员可读的形式 */
    private static DataRetentionService service(InspectIngestMapper mapper, boolean enabled, int days)
            throws Exception {
        DataRetentionService service = new DataRetentionService(mapper);
        setField(service, "enabled", enabled);
        setField(service, "submitRecordDays", days);
        return service;
    }

    private static void setField(DataRetentionService service, String name, Object value) throws Exception {
        var field = DataRetentionService.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(service, value);
    }

    @Test
    @DisplayName("未启用时一条都不删，也不会碰数据库")
    void shouldNotPurgeWhenDisabled() throws Exception {
        InspectIngestMapper mapper = mock(InspectIngestMapper.class);
        DataRetentionService service = service(mapper, false, 730);

        assertEquals(0, service.purgeExpiredSubmitRecords());
        verify(mapper, never()).deleteSubmitRecordsBefore(anyString());
    }

    @Test
    @DisplayName("启用后按 UTC 的「今天 - 保留天数」00:00:00 作为删除边界")
    void shouldPurgeUpToUtcBoundary() throws Exception {
        InspectIngestMapper mapper = mock(InspectIngestMapper.class);
        when(mapper.deleteSubmitRecordsBefore(anyString())).thenReturn(42);
        DataRetentionService service = service(mapper, true, 30);

        int deleted = service.purgeExpiredSubmitRecords();

        assertEquals(42, deleted);
        ArgumentCaptor<String> boundary = ArgumentCaptor.forClass(String.class);
        verify(mapper).deleteSubmitRecordsBefore(boundary.capture());

        String expected = LocalDate.now(ZoneOffset.UTC).minusDays(30).toString();
        assertTrue(
                boundary.getValue().startsWith(expected + " 00:00:00"),
                "边界应是 UTC 当天 00:00:00，实际为 " + boundary.getValue());
    }

    @Test
    @DisplayName("保留天数配置非法时抛错，而不是把整张表删掉")
    void shouldRejectInvalidRetentionDays() throws Exception {
        InspectIngestMapper mapper = mock(InspectIngestMapper.class);
        DataRetentionService service = service(mapper, true, 0);

        assertThrows(IllegalArgumentException.class, service::purgeExpiredSubmitRecords);
        verify(mapper, never()).deleteSubmitRecordsBefore(anyString());
    }
}

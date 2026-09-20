package com.inspectstats.service;

import com.inspectstats.dto.BatchReportRequest;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.entity.InspectGenerationRecord;
import com.inspectstats.exception.BusinessException;
import com.inspectstats.mapper.InspectGenerationRecordMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.UncategorizedSQLException;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * InspectReportService 单元测试。
 *
 * <p>该服务是上报链路（POST /api/v1/inspect/report 与 /report/batch）的实现，
 * 接口地址与功能保持不变，本测试锁定其现有行为。</p>
 */
@ExtendWith(MockitoExtension.class)
class InspectReportServiceTest {

    @Mock
    private InspectGenerationRecordMapper recordMapper;

    private InspectReportService service;

    @BeforeEach
    void setUp() {
        service = new InspectReportService(recordMapper);
    }

    @Nested
    @DisplayName("单条上报")
    class SingleReport {

        @Test
        @DisplayName("正常上报 — 返回 trackId 且 isDuplicate=false")
        void shouldReportSuccessfully() {
            when(recordMapper.insert(any(InspectGenerationRecord.class))).thenReturn(1);

            var result = service.report("client-bj-01", "req-001",
                    buildRequest("zhang.san", "disk_usage", "infrastructure"));

            assertNotNull(result.trackId());
            assertTrue(result.trackId().startsWith("trk-"));
            assertFalse(result.isDuplicate());

            ArgumentCaptor<InspectGenerationRecord> captor =
                    ArgumentCaptor.forClass(InspectGenerationRecord.class);
            verify(recordMapper).insert(captor.capture());
            InspectGenerationRecord saved = captor.getValue();

            assertEquals("req-001", saved.getRequestId());
            assertEquals("client-bj-01", saved.getClientId());
            assertEquals("zhang.san", saved.getUserId());
            assertEquals("disk_usage", saved.getInspectType());
            assertEquals("infrastructure", saved.getCategory());
            assertEquals(85, saved.getCodeLines());
            assertNotNull(saved.getGeneratedAt());
            assertNotNull(saved.getRecordedAt());
            // department / pdu 为 NOT NULL，必须落非空值否则插入失败
            assertNotNull(saved.getDepartment());
            assertNotNull(saved.getPdu());
            assertEquals(saved.getTrackId(), result.trackId());
        }

        @Test
        @DisplayName("request_id 唯一约束冲突 — 走 DB 幂等兜底并返回已存在的 trackId")
        void shouldFallBackToDbIdempotency() {
            when(recordMapper.insert(any(InspectGenerationRecord.class)))
                    .thenThrow(new DuplicateKeyException(
                            "UNIQUE constraint failed: inspect_generation_records.request_id"));
            when(recordMapper.findByRequestId("req-dup")).thenReturn(
                    InspectGenerationRecord.builder()
                            .trackId("trk-existing")
                            .requestId("req-dup")
                            .recordedAt(LocalDateTime.now())
                            .build());

            var result = service.report("client-bj-01", "req-dup",
                    buildRequest("zhang.san", "disk_usage", "infrastructure"));

            assertTrue(result.isDuplicate());
            assertEquals("trk-existing", result.trackId());
        }

        @Test
        @DisplayName("SQLite 未分类约束异常 — 仍能识别 request_id 并走幂等兜底")
        void shouldFallBackOnUncategorizedConstraint() {
            when(recordMapper.insert(any(InspectGenerationRecord.class)))
                    .thenThrow(new UncategorizedSQLException("insert",
                            "INSERT INTO inspect_generation_records ...",
                            new SQLException("UNIQUE constraint failed: "
                                    + "inspect_generation_records.request_id")));
            when(recordMapper.findByRequestId("req-sqlite")).thenReturn(
                    InspectGenerationRecord.builder()
                            .trackId("trk-sqlite")
                            .requestId("req-sqlite")
                            .recordedAt(LocalDateTime.now())
                            .build());

            var result = service.report("client-bj-01", "req-sqlite",
                    buildRequest("zhang.san", "disk_usage", "infrastructure"));

            assertTrue(result.isDuplicate());
            assertEquals("trk-sqlite", result.trackId());
        }

        @Test
        @DisplayName("唯一约束冲突但非 request_id — 原样抛出")
        void shouldRethrowUnrelatedDuplicateKey() {
            when(recordMapper.insert(any(InspectGenerationRecord.class)))
                    .thenThrow(new DuplicateKeyException(
                            "duplicate key value violates unique constraint \"some_other_key\""));

            assertThrows(DuplicateKeyException.class, () -> service.report("client-bj-01", "req-x",
                    buildRequest("zhang.san", "disk_usage", "infrastructure")));
        }
    }

    @Nested
    @DisplayName("批量上报")
    class BatchReport {

        @Test
        @DisplayName("全部成功 — total=success，无失败明细")
        void shouldReportAllSuccessfully() {
            when(recordMapper.insert(any(InspectGenerationRecord.class))).thenReturn(1);

            var result = service.batchReport("client-bj-01", "batch-ok", batchOf(
                    buildRequest("zhang.san", "disk_usage", "infrastructure"),
                    buildRequest("li.si", "cpu_load", "infrastructure")));

            assertEquals(2, result.total());
            assertEquals(2, result.success());
            assertEquals(0, result.failed());
            assertTrue(result.failures().isEmpty());
        }

        @Test
        @DisplayName("部分失败 — 业务异常与未知异常分别计入失败明细")
        void shouldHandleMixedBatch() {
            when(recordMapper.insert(any(InspectGenerationRecord.class)))
                    .thenReturn(1)
                    .thenThrow(BusinessException.invalidType("bad_type"))
                    .thenThrow(new IllegalStateException("db down"));

            var result = service.batchReport("client-bj-01", "batch-mixed", batchOf(
                    buildRequest("zhang.san", "disk_usage", "infrastructure"),
                    buildRequest("li.si", "bad_type", "infrastructure"),
                    buildRequest("wang.wu", "cpu_load", "infrastructure")));

            assertEquals(3, result.total());
            assertEquals(1, result.success());
            assertEquals(2, result.failed());
            assertEquals(2, result.failures().size());
            assertTrue(result.failures().get(0).reason().contains("Invalid inspection type"));
            assertTrue(result.failures().get(1).reason().startsWith("5000:"));
        }
    }

    // ---- 辅助方法 ----

    private BatchReportRequest batchOf(ReportRequest... reports) {
        BatchReportRequest batch = new BatchReportRequest();
        batch.setReports(List.of(reports));
        return batch;
    }

    private ReportRequest buildRequest(String userId, String type, String category) {
        ReportRequest.ReporterInfo reporter = new ReportRequest.ReporterInfo();
        reporter.setUserId(userId);

        ReportRequest.InspectItemInfo item = new ReportRequest.InspectItemInfo();
        item.setInspectId("insp-" + System.currentTimeMillis());
        item.setType(type);
        item.setTarget("web-server-01");
        item.setCategory(category);
        item.setOmrpAddress("http://10.0.1.50:8080");
        item.setResponsibilityArea(userId);
        item.setParameters(Map.of("timeout", 30, "retry", 3));

        ReportRequest.GenerationInfo gen = new ReportRequest.GenerationInfo();
        gen.setGeneratedAt("2026-06-09T18:30:00+08:00");
        gen.setCodeLines(85);
        gen.setTemplateName(type);
        gen.setTemplateVersion("1.0.0");
        gen.setCliVersion("2.1.0");
        gen.setSourceIp("10.53.68.68");
        gen.setHostname("ops-bj-04");

        ReportRequest req = new ReportRequest();
        req.setReporter(reporter);
        req.setInspectItem(item);
        req.setGeneration(gen);
        return req;
    }
}

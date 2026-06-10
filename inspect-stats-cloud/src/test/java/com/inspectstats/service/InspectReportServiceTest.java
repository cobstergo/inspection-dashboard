package com.inspectstats.service;

import com.inspectstats.cache.*;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.entity.InspectGenerationRecord;
import com.inspectstats.exception.BusinessException;
import com.inspectstats.mapper.InspectGenerationRecordMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InspectReportServiceTest {

    @Mock private InspectGenerationRecordMapper recordMapper;
    @Mock private TypeDictCache typeDictCache;

    private RateLimiter rateLimiter;
    private IdempotencyCache idempotencyCache;
    private InspectReportService service;

    @BeforeEach
    void setUp() {
        rateLimiter = new RateLimiter(60, 100, 1000);
        idempotencyCache = new IdempotencyCache(86400, 1000);
        service = new InspectReportService(recordMapper, rateLimiter, idempotencyCache, typeDictCache);
    }

    @Test
    void shouldReportSuccessfully() {
        when(typeDictCache.isValid("disk_usage")).thenReturn(true);
        when(typeDictCache.getCategory("disk_usage")).thenReturn("infrastructure");
        when(recordMapper.insert(any(InspectGenerationRecord.class))).thenReturn(1);

        ReportRequest req = buildRequest("disk_usage", "infrastructure");

        var result = service.report("client-1", "req-001", req);

        assertNotNull(result.trackId());
        assertTrue(result.trackId().startsWith("trk-"));
        assertFalse(result.isDuplicate());
    }

    @Test
    void shouldRejectInvalidType() {
        when(typeDictCache.isValid("invalid_type")).thenReturn(false);
        when(typeDictCache.getCategory("invalid_type")).thenReturn(null);

        ReportRequest req = buildRequest("invalid_type", "infrastructure");

        assertThrows(BusinessException.class, () ->
                service.report("client-1", "req-002", req));
    }

    @Test
    void shouldDetectDuplicateViaCache() {
        when(typeDictCache.isValid("disk_usage")).thenReturn(true);
        when(typeDictCache.getCategory("disk_usage")).thenReturn("infrastructure");

        ReportRequest req = buildRequest("disk_usage", "infrastructure");
        var first = service.report("client-1", "req-dup", req);
        assertFalse(first.isDuplicate());

        var second = service.report("client-1", "req-dup", req);
        assertTrue(second.isDuplicate());
    }

    private ReportRequest buildRequest(String type, String category) {
        ReportRequest.ReporterInfo reporter = new ReportRequest.ReporterInfo();
        reporter.setUserId("user-1");
        reporter.setUserName("TestUser");
        reporter.setTeam("test-team");
        reporter.setDepartment("dept");
        reporter.setPdu("pdu-1");

        ReportRequest.InspectItemInfo item = new ReportRequest.InspectItemInfo();
        item.setInspectId("insp-001");
        item.setType(type);
        item.setTarget("192.168.1.1");
        item.setCategory(category);
        item.setOmrpAddress("omrp://default");
        item.setResponsibilityArea("default-area");

        ReportRequest.GenerationInfo gen = new ReportRequest.GenerationInfo();
        gen.setGeneratedAt("2026-06-09T10:00:00+08:00");
        gen.setCodeLines(100);
        gen.setTemplateName("disk_usage");
        gen.setSourceIp("10.0.0.1");
        gen.setHostname("test-host");

        ReportRequest req = new ReportRequest();
        req.setReporter(reporter);
        req.setInspectItem(item);
        req.setGeneration(gen);
        return req;
    }
}

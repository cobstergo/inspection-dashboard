package com.inspectstats.service;

import com.inspectstats.cache.*;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.entity.InspectGenerationRecord;
import com.inspectstats.exception.BusinessException;
import com.inspectstats.repository.InspectGenerationRecordRepository;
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

    @Mock private InspectGenerationRecordRepository recordRepo;
    @Mock private TypeDictCache typeDictCache;

    private RateLimiter rateLimiter;
    private IdempotencyCache idempotencyCache;
    private InspectReportService service;

    @BeforeEach
    void setUp() {
        rateLimiter = new RateLimiter(60, 100, 1000);
        idempotencyCache = new IdempotencyCache(86400, 1000);
        service = new InspectReportService(recordRepo, rateLimiter, idempotencyCache, typeDictCache);
    }

    @Test
    void shouldReportSuccessfully() {
        // given
        when(typeDictCache.isValid("disk_usage")).thenReturn(true);
        when(typeDictCache.getCategory("disk_usage")).thenReturn("infrastructure");
        when(recordRepo.save(any(InspectGenerationRecord.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ReportRequest req = buildRequest("disk_usage", "infrastructure");

        // when
        var result = service.report("client-1", "req-001", req);

        // then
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
    void shouldDetectDuplicate() {
        when(typeDictCache.isValid("disk_usage")).thenReturn(true);
        when(typeDictCache.getCategory("disk_usage")).thenReturn("infrastructure");
        when(recordRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ReportRequest req = buildRequest("disk_usage", "infrastructure");

        // first request
        var r1 = service.report("c1", "req-dup", req);
        assertFalse(r1.isDuplicate());

        // duplicate
        var r2 = service.report("c1", "req-dup", req);
        assertTrue(r2.isDuplicate());
    }

    @Test
    void shouldBlockRateLimitedClient() {
        RateLimiter strict = new RateLimiter(60, 2, 100);
        InspectReportService svc = new InspectReportService(recordRepo, strict, idempotencyCache, typeDictCache);
        when(typeDictCache.isValid("disk_usage")).thenReturn(true);
        when(typeDictCache.getCategory("disk_usage")).thenReturn("infrastructure");
        when(recordRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ReportRequest req = buildRequest("disk_usage", "infrastructure");
        svc.report("c-rate", "req-a", req);
        svc.report("c-rate", "req-b", req);

        assertThrows(BusinessException.class, () ->
                svc.report("c-rate", "req-c", req));
    }

    private ReportRequest buildRequest(String type, String category) {
        ReportRequest req = new ReportRequest();
        ReportRequest.ReporterInfo reporter = new ReportRequest.ReporterInfo();
        reporter.setUserId("test.user");
        reporter.setDepartment("平台研发部");
        reporter.setPdu("PDU-基础平台");
        req.setReporter(reporter);

        ReportRequest.InspectItemInfo item = new ReportRequest.InspectItemInfo();
        item.setInspectId("insp-test-001");
        item.setType(type);
        item.setTarget("web-01");
        item.setCategory(category);
        item.setOmrpAddress("http://10.0.1.50:8080");
        item.setResponsibilityArea("test.user");
        req.setInspectItem(item);

        ReportRequest.GenerationInfo gen = new ReportRequest.GenerationInfo();
        gen.setGeneratedAt("2026-06-09T10:00:00+08:00");
        gen.setCodeLines(32);
        req.setGeneration(gen);
        return req;
    }
}

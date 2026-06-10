package com.inspectstats.service;

import com.inspectstats.cache.*;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.entity.InspectGenerationRecord;
import com.inspectstats.exception.BusinessException;
import com.inspectstats.mapper.InspectGenerationRecordMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * InspectReportService 全场景单元测试。
 */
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

    // ================================================================
    // 正常上报
    // ================================================================
    @Nested
    @DisplayName("正常上报流程")
    class NormalReport {

        @Test
        @DisplayName("disk_usage 上报成功 — 返回 trackId")
        void shouldReportSuccessfully() {
            when(typeDictCache.isValid("disk_usage")).thenReturn(true);
            when(typeDictCache.getCategory("disk_usage")).thenReturn("infrastructure");
            when(recordMapper.insert(any(InspectGenerationRecord.class))).thenReturn(1);

            ReportRequest req = buildRequest("disk_usage", "infrastructure");
            var result = service.report("client-bj-01", "req-001", req);

            assertNotNull(result.trackId());
            assertTrue(result.trackId().startsWith("trk-"));
            assertFalse(result.isDuplicate());
            verify(recordMapper).insert(any(InspectGenerationRecord.class));
        }

        @Test
        @DisplayName("category 为空 — 从字典自动获取")
        void shouldAutoFillCategory() {
            when(typeDictCache.isValid("cpu_load")).thenReturn(true);
            when(typeDictCache.getCategory("cpu_load")).thenReturn("infrastructure");
            when(recordMapper.insert(any(InspectGenerationRecord.class))).thenReturn(1);

            ReportRequest req = buildRequest("cpu_load", null);
            var result = service.report("client-bj-01", "req-002", req);

            assertFalse(result.isDuplicate());
            verify(recordMapper).insert(any(InspectGenerationRecord.class));
        }

        @Test
        @DisplayName("多用户并行上报 — 各自独立")
        void shouldHandleConcurrentReports() {
            when(typeDictCache.isValid(anyString())).thenReturn(true);
            when(typeDictCache.getCategory(anyString())).thenReturn("infrastructure");
            when(recordMapper.insert(any(InspectGenerationRecord.class))).thenReturn(1);

            var r1 = service.report("client-bj-01", "req-zhang-001",
                    buildRequestForUser("zhang.san", "张三", "基础运维组"));
            var r2 = service.report("client-sh-01", "req-li-001",
                    buildRequestForUser("li.si", "李四", "应用运维组"));
            var r3 = service.report("client-gz-01", "req-wang-001",
                    buildRequestForUser("wang.wu", "王五", "基础运维组"));

            assertNotEquals(r1.trackId(), r2.trackId());
            assertNotEquals(r2.trackId(), r3.trackId());
            verify(recordMapper, times(3)).insert(any(InspectGenerationRecord.class));
        }
    }

    // ================================================================
    // 幂等去重
    // ================================================================
    @Nested
    @DisplayName("幂等去重")
    class Idempotency {

        @Test
        @DisplayName("相同 requestId — 缓存命中返回重复标记")
        void shouldDetectDuplicateViaCache() {
            when(typeDictCache.isValid("disk_usage")).thenReturn(true);
            when(typeDictCache.getCategory("disk_usage")).thenReturn("infrastructure");
            when(recordMapper.insert(any(InspectGenerationRecord.class))).thenReturn(1);

            ReportRequest req = buildRequest("disk_usage", "infrastructure");

            // 第一次：正常上报
            var first = service.report("client-bj-01", "req-dup-001", req);
            assertFalse(first.isDuplicate());

            // 第二次：缓存命中，返回重复
            var second = service.report("client-bj-01", "req-dup-001", req);
            assertTrue(second.isDuplicate());
            assertEquals(first.trackId(), second.trackId());

            // DB insert 只调用一次
            verify(recordMapper, times(1)).insert(any(InspectGenerationRecord.class));
        }

        @Test
        @DisplayName("不同 requestId — 各自独立")
        void shouldTreatDifferentRequestIdsAsSeparate() {
            when(typeDictCache.isValid(anyString())).thenReturn(true);
            when(typeDictCache.getCategory(anyString())).thenReturn("infrastructure");
            when(recordMapper.insert(any(InspectGenerationRecord.class))).thenReturn(1);

            ReportRequest req = buildRequest("disk_usage", "infrastructure");

            var r1 = service.report("client-bj-01", "req-a", req);
            var r2 = service.report("client-bj-01", "req-b", req);

            assertNotEquals(r1.trackId(), r2.trackId());
            verify(recordMapper, times(2)).insert(any(InspectGenerationRecord.class));
        }
    }

    // ================================================================
    // 类型校验
    // ================================================================
    @Nested
    @DisplayName("巡检类型校验")
    class TypeValidation {

        @Test
        @DisplayName("类型不存在 — 抛出异常")
        void shouldRejectNonexistentType() {
            when(typeDictCache.isValid("bad_type")).thenReturn(false);
            when(typeDictCache.getCategory("bad_type")).thenReturn(null);

            ReportRequest req = buildRequest("bad_type", "infrastructure");

            BusinessException ex = assertThrows(BusinessException.class, () ->
                    service.report("client-bj-01", "req-bad-type", req));
            assertTrue(ex.getMessage().contains("类型不存在"));
        }

        @Test
        @DisplayName("类型已禁用 — 抛出异常")
        void shouldRejectDisabledType() {
            when(typeDictCache.isValid("deprecated_type")).thenReturn(false);
            when(typeDictCache.getCategory("deprecated_type")).thenReturn("infrastructure");

            ReportRequest req = buildRequest("deprecated_type", "infrastructure");

            BusinessException ex = assertThrows(BusinessException.class, () ->
                    service.report("client-bj-01", "req-disabled", req));
            assertTrue(ex.getMessage().contains("类型已禁用"));
        }
    }

    // ================================================================
    // 限流
    // ================================================================
    @Nested
    @DisplayName("限流")
    class RateLimiting {

        @Test
        @DisplayName("超频 — 抛出 429")
        void shouldRejectOverLimit() {
            when(typeDictCache.isValid("disk_usage")).thenReturn(true);
            when(typeDictCache.getCategory("disk_usage")).thenReturn("infrastructure");
            when(recordMapper.insert(any(InspectGenerationRecord.class))).thenReturn(1);

            ReportRequest req = buildRequest("disk_usage", "infrastructure");
            RateLimiter strictLimiter = new RateLimiter(60, 3, 100);
            InspectReportService strictService = new InspectReportService(
                    recordMapper, strictLimiter, idempotencyCache, typeDictCache);

            // 前3次通过
            strictService.report("abuser", "req-1", req);
            strictService.report("abuser", "req-2", req);
            strictService.report("abuser", "req-3", req);

            // 第4次超限
            BusinessException ex = assertThrows(BusinessException.class, () ->
                    strictService.report("abuser", "req-4", req));
            assertEquals(429, ex.getCode());
            assertTrue(ex.getMessage().contains("请求频率超限"));
        }
    }

    // ================================================================
    // 批量上报
    // ================================================================
    @Nested
    @DisplayName("批量上报")
    class BatchReport {

        @Test
        @DisplayName("全部成功")
        void shouldBatchAllSuccess() {
            when(typeDictCache.isValid(anyString())).thenReturn(true);
            when(typeDictCache.getCategory(anyString())).thenReturn("infrastructure");
            when(recordMapper.insert(any(InspectGenerationRecord.class))).thenReturn(1);

            List<ReportRequest> reports = List.of(
                    buildRequest("disk_usage", "infrastructure"),
                    buildRequest("cpu_load", "infrastructure"),
                    buildRequest("memory_usage", "infrastructure"));

            var batchReq = new com.inspectstats.dto.BatchReportRequest();
            batchReq.setReports(reports);

            var result = service.batchReport("client-bj-01", "batch-001", batchReq);

            assertEquals(3, result.total());
            assertEquals(3, result.success());
            assertEquals(0, result.failed());
            verify(recordMapper, times(3)).insert(any(InspectGenerationRecord.class));
        }

        @Test
        @DisplayName("包含无效类型 — 部分失败")
        void shouldHandleMixedBatch() {
            when(typeDictCache.isValid("disk_usage")).thenReturn(true);
            when(typeDictCache.isValid("bad_type")).thenReturn(false);
            when(typeDictCache.getCategory(anyString())).thenReturn(null);
            when(recordMapper.insert(any(InspectGenerationRecord.class))).thenReturn(1);

            List<ReportRequest> reports = List.of(
                    buildRequest("disk_usage", "infrastructure"),
                    buildRequest("bad_type", "infrastructure"),
                    buildRequest("disk_usage", "infrastructure"));

            var batchReq = new com.inspectstats.dto.BatchReportRequest();
            batchReq.setReports(reports);

            var result = service.batchReport("client-bj-01", "batch-mixed", batchReq);

            assertEquals(3, result.total());
            assertEquals(2, result.success());
            assertEquals(1, result.failed());
            assertEquals(1, result.failures().size());
            assertTrue(result.failures().get(0).reason().contains("类型不存在"));
        }
    }

    // ---- 辅助方法 ----

    private ReportRequest buildRequest(String type, String category) {
        return buildRequestForUser("zhang.san", "张三", "基础运维组", type, category);
    }

    private ReportRequest buildRequestForUser(String userId, String userName, String team) {
        return buildRequestForUser(userId, userName, team, "disk_usage", "infrastructure");
    }

    private ReportRequest buildRequestForUser(String userId, String userName, String team,
                                               String type, String category) {
        ReportRequest.ReporterInfo reporter = new ReportRequest.ReporterInfo();
        reporter.setUserId(userId);
        reporter.setUserName(userName);
        reporter.setTeam(team);
        reporter.setDepartment("平台研发部");
        reporter.setPdu("PDU-基础平台");

        ReportRequest.InspectItemInfo item = new ReportRequest.InspectItemInfo();
        item.setInspectId("insp-" + System.currentTimeMillis());
        item.setType(type);
        item.setTarget("web-server-01");
        item.setCategory(category);
        item.setOmrpAddress("http://10.0.1.50:8080");
        item.setResponsibilityArea("zhang.san");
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

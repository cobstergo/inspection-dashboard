package com.inspectstats.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.cache.*;
import com.inspectstats.dto.BatchReportRequest;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.mapper.InspectGenerationRecordMapper;
import com.inspectstats.service.InspectReportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * InspectReportController 全接口单元测试。
 */
@WebMvcTest(InspectReportController.class)
class InspectReportControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockBean private InspectReportService reportService;
    @MockBean private InspectGenerationRecordMapper recordMapper;
    @MockBean private RateLimiter rateLimiter;
    @MockBean private IdempotencyCache idempotencyCache;
    @MockBean private TypeDictCache typeDictCache;

    @BeforeEach
    void setUp() {
        when(reportService.report(anyString(), anyString(), any()))
                .thenReturn(new InspectReportService.ReportResult(
                        "trk-20260609-a1b2c3d4", "2026-06-09T18:30:00", false));
    }

    // ================================================================
    // POST /api/v1/inspect/report
    // ================================================================
    @Nested
    @DisplayName("POST /api/v1/inspect/report")
    class SingleReportTests {

        @Test
        @DisplayName("正常上报 — 张三上报 disk_usage 巡检项")
        void shouldAcceptValidReport() throws Exception {
            String json = objectMapper.writeValueAsString(buildRealisticRequest(
                    "zhang.san", "张三", "基础运维组", "平台研发部", "PDU-基础平台",
                    "disk_usage", "web-server-01", "infrastructure",
                    "http://10.0.1.50:8080", "zhang.san", 85));

            mockMvc.perform(post("/api/v1/inspect/report")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json)
                            .header("X-Request-ID", "req-demo-001")
                            .header("X-Client-ID", "client-bj-01"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.track_id").value("trk-20260609-a1b2c3d4"))
                    .andExpect(jsonPath("$.data.recorded_at").value("2026-06-09T18:30:00"))
                    .andExpect(jsonPath("$.data.is_duplicate").value(false));
        }

        @Test
        @DisplayName("重复上报 — 幂等返回已有 trackId")
        void shouldReturnDuplicate() throws Exception {
            when(reportService.report(eq("client-bj-01"), eq("req-dup-001"), any()))
                    .thenReturn(new InspectReportService.ReportResult(
                            "trk-20260608-xyz", "2026-06-08T10:00:00", true));

            String json = objectMapper.writeValueAsString(buildMinimalRequest());

            mockMvc.perform(post("/api/v1/inspect/report")
                            .contentType(MediaType.APPLICATION_JSON).content(json)
                            .header("X-Request-ID", "req-dup-001")
                            .header("X-Client-ID", "client-bj-01"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.is_duplicate").value(true))
                    .andExpect(jsonPath("$.data.track_id").value("trk-20260608-xyz"));
        }

        @Test
        @DisplayName("缺少 X-Request-ID — 返回 1001")
        void shouldRejectMissingRequestId() throws Exception {
            String json = objectMapper.writeValueAsString(buildMinimalRequest());

            mockMvc.perform(post("/api/v1/inspect/report")
                            .contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(1001))
                    .andExpect(jsonPath("$.message").value("缺少必填参数: X-Request-ID"));
        }

        @Test
        @DisplayName("无 X-Client-ID — 使用 remoteAddr (127.0.0.1)")
        void shouldUseDefaultClientId() throws Exception {
            String json = objectMapper.writeValueAsString(buildMinimalRequest());

            mockMvc.perform(post("/api/v1/inspect/report")
                            .contentType(MediaType.APPLICATION_JSON).content(json)
                            .header("X-Request-ID", "req-no-client"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(0));
        }

        @Test
        @DisplayName("请求体缺少必填字段 — 400 校验失败")
        void shouldRejectInvalidBody() throws Exception {
            String json = "{\"reporter\":{\"user_id\":\"test\"}}";

            mockMvc.perform(post("/api/v1/inspect/report")
                            .contentType(MediaType.APPLICATION_JSON).content(json)
                            .header("X-Request-ID", "req-invalid"))
                    .andExpect(status().isBadRequest());
        }
    }

    // ================================================================
    // POST /api/v1/inspect/report/batch
    // ================================================================
    @Nested
    @DisplayName("POST /api/v1/inspect/report/batch")
    class BatchReportTests {

        @Test
        @DisplayName("批量上报 — 3条成功")
        void shouldAcceptBatchReport() throws Exception {
            when(reportService.batchReport(anyString(), anyString(), any()))
                    .thenReturn(new InspectReportService.BatchReportResult(3, 3, 0, List.of()));

            ReportRequest r1 = buildMinimalRequest();
            ReportRequest r2 = buildMinimalRequest();
            ReportRequest r3 = buildMinimalRequest();
            BatchReportRequest batch = new BatchReportRequest();
            batch.setReports(List.of(r1, r2, r3));

            String json = objectMapper.writeValueAsString(batch);

            mockMvc.perform(post("/api/v1/inspect/report/batch")
                            .contentType(MediaType.APPLICATION_JSON).content(json)
                            .header("X-Request-ID", "req-batch-001")
                            .header("X-Client-ID", "client-sh-01"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(3))
                    .andExpect(jsonPath("$.data.success").value(3))
                    .andExpect(jsonPath("$.data.failed").value(0));
        }

        @Test
        @DisplayName("批量上报 — 部分失败")
        void shouldReportPartialFailure() throws Exception {
            InspectReportService.FailureItem fail = new InspectReportService.FailureItem(
                    "insp-bad", "2001: 巡检类型不合法: bad_type（类型不存在）");
            when(reportService.batchReport(anyString(), anyString(), any()))
                    .thenReturn(new InspectReportService.BatchReportResult(3, 2, 1, List.of(fail)));

            ReportRequest r1 = buildMinimalRequest();
            BatchReportRequest batch = new BatchReportRequest();
            batch.setReports(List.of(r1, r1, r1));

            String json = objectMapper.writeValueAsString(batch);

            mockMvc.perform(post("/api/v1/inspect/report/batch")
                            .contentType(MediaType.APPLICATION_JSON).content(json)
                            .header("X-Request-ID", "req-batch-002")
                            .header("X-Client-ID", "client-gz-01"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(3))
                    .andExpect(jsonPath("$.data.success").value(2))
                    .andExpect(jsonPath("$.data.failed").value(1))
                    .andExpect(jsonPath("$.data.failures[0].inspect_id").value("insp-bad"));
        }

        @Test
        @DisplayName("批量上报 — 缺少 X-Request-ID")
        void shouldRejectBatchMissingRequestId() throws Exception {
            BatchReportRequest batch = new BatchReportRequest();
            batch.setReports(List.of(buildMinimalRequest()));

            String json = objectMapper.writeValueAsString(batch);

            mockMvc.perform(post("/api/v1/inspect/report/batch")
                            .contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(1001));
        }
    }

    // ---- 辅助方法 ----

    private ReportRequest buildMinimalRequest() {
        return buildRealisticRequest(
                "zhang.san", "张三", "基础运维组", "平台研发部", "PDU-基础平台",
                "disk_usage", "web-server-01", "infrastructure",
                "http://10.0.1.50:8080", "zhang.san", 85);
    }

    private ReportRequest buildRealisticRequest(
            String userId, String userName, String team, String department, String pdu,
            String type, String target, String category, String omrp, String respArea, int codeLines) {

        ReportRequest.ReporterInfo reporter = new ReportRequest.ReporterInfo();
        reporter.setUserId(userId);
        reporter.setUserName(userName);
        reporter.setTeam(team);
        reporter.setDepartment(department);
        reporter.setPdu(pdu);

        ReportRequest.InspectItemInfo item = new ReportRequest.InspectItemInfo();
        item.setInspectId("insp-" + System.currentTimeMillis());
        item.setType(type);
        item.setTarget(target);
        item.setCategory(category);
        item.setOmrpAddress(omrp);
        item.setResponsibilityArea(respArea);
        item.setParameters(Map.of("timeout", 30, "retry", 3));

        ReportRequest.GenerationInfo gen = new ReportRequest.GenerationInfo();
        gen.setGeneratedAt("2026-06-09T18:30:00+08:00");
        gen.setCodeLines(codeLines);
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

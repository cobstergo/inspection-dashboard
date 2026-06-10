package com.inspectstats.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.dto.BatchReportRequest;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.service.InspectReportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * InspectReportController 全接口单元测试 (standalone MockMvc)。
 */
@ExtendWith(MockitoExtension.class)
class InspectReportControllerTest {

    @Mock private InspectReportService reportService;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new InspectReportController(reportService))
                .setControllerAdvice(new com.inspectstats.exception.GlobalExceptionHandler())
                .build();

        when(reportService.report(anyString(), anyString(), any()))
                .thenReturn(new InspectReportService.ReportResult(
                        "trk-20260609-a1b2c3d4", "2026-06-09T18:30:00", false));
    }

    @Test
    @DisplayName("POST /report — 正常上报")
    void shouldAcceptValidReport() throws Exception {
        String json = objectMapper.writeValueAsString(buildRequest(
                "zhang.san", "张三", "基础运维组", "平台研发部", "PDU-基础平台",
                "disk_usage", "web-server-01", "infrastructure",
                "http://10.0.1.50:8080", "zhang.san", 85));

        mockMvc.perform(post("/api/v1/inspect/report")
                        .contentType(MediaType.APPLICATION_JSON).content(json)
                        .header("X-Request-ID", "req-001")
                        .header("X-Client-ID", "client-bj-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.track_id").value("trk-20260609-a1b2c3d4"))
                .andExpect(jsonPath("$.data.is_duplicate").value(false));
    }

    @Test
    @DisplayName("POST /report — 重复上报（幂等）")
    void shouldReturnDuplicate() throws Exception {
        when(reportService.report(eq("client-bj-01"), eq("req-dup"), any()))
                .thenReturn(new InspectReportService.ReportResult(
                        "trk-old", "2026-06-08T10:00:00", true));

        String json = objectMapper.writeValueAsString(buildMinimal());

        mockMvc.perform(post("/api/v1/inspect/report")
                        .contentType(MediaType.APPLICATION_JSON).content(json)
                        .header("X-Request-ID", "req-dup")
                        .header("X-Client-ID", "client-bj-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.is_duplicate").value(true));
    }

    @Test
    @DisplayName("POST /report — 缺少 X-Request-ID")
    void shouldRejectMissingRequestId() throws Exception {
        String json = objectMapper.writeValueAsString(buildMinimal());

        mockMvc.perform(post("/api/v1/inspect/report")
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    @DisplayName("POST /report — 无 X-Client-ID（回退到 IP）")
    void shouldUseRemoteAddrFallback() throws Exception {
        String json = objectMapper.writeValueAsString(buildMinimal());

        mockMvc.perform(post("/api/v1/inspect/report")
                        .contentType(MediaType.APPLICATION_JSON).content(json)
                        .header("X-Request-ID", "req-no-client"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    @DisplayName("POST /report/batch — 批量上报全部成功")
    void shouldAcceptBatchReport() throws Exception {
        when(reportService.batchReport(anyString(), anyString(), any()))
                .thenReturn(new InspectReportService.BatchReportResult(3, 3, 0, List.of()));

        BatchReportRequest batch = new BatchReportRequest();
        batch.setReports(List.of(buildMinimal(), buildMinimal(), buildMinimal()));
        String json = objectMapper.writeValueAsString(batch);

        mockMvc.perform(post("/api/v1/inspect/report/batch")
                        .contentType(MediaType.APPLICATION_JSON).content(json)
                        .header("X-Request-ID", "batch-001")
                        .header("X-Client-ID", "client-sh-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.success").value(3))
                .andExpect(jsonPath("$.data.failed").value(0));
    }

    @Test
    @DisplayName("POST /report/batch — 部分失败")
    void shouldReportPartialFailure() throws Exception {
        InspectReportService.FailureItem fail = new InspectReportService.FailureItem(
                "insp-bad", "2001: 巡检类型不合法: bad_type");
        when(reportService.batchReport(anyString(), anyString(), any()))
                .thenReturn(new InspectReportService.BatchReportResult(3, 2, 1, List.of(fail)));

        BatchReportRequest batch = new BatchReportRequest();
        batch.setReports(List.of(buildMinimal(), buildMinimal(), buildMinimal()));
        String json = objectMapper.writeValueAsString(batch);

        mockMvc.perform(post("/api/v1/inspect/report/batch")
                        .contentType(MediaType.APPLICATION_JSON).content(json)
                        .header("X-Request-ID", "batch-002")
                        .header("X-Client-ID", "client-gz-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.success").value(2))
                .andExpect(jsonPath("$.data.failed").value(1))
                .andExpect(jsonPath("$.data.failures[0].inspect_id").value("insp-bad"));
    }

    @Test
    @DisplayName("POST /report/batch — 缺少 X-Request-ID")
    void shouldRejectBatchMissingRequestId() throws Exception {
        BatchReportRequest batch = new BatchReportRequest();
        batch.setReports(List.of(buildMinimal()));
        String json = objectMapper.writeValueAsString(batch);

        mockMvc.perform(post("/api/v1/inspect/report/batch")
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    // ---- helpers ----

    private ReportRequest buildMinimal() {
        return buildRequest("zhang.san", "张三", "基础运维组", "平台研发部", "PDU-基础平台",
                "disk_usage", "web-server-01", "infrastructure",
                "http://10.0.1.50:8080", "zhang.san", 85);
    }

    private ReportRequest buildRequest(String userId, String userName, String team,
                                        String dept, String pdu, String type, String target,
                                        String category, String omrp, String respArea, int codeLines) {
        ReportRequest.ReporterInfo reporter = new ReportRequest.ReporterInfo();
        reporter.setUserId(userId);
        reporter.setUserName(userName);
        reporter.setTeam(team);
        reporter.setDepartment(dept);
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

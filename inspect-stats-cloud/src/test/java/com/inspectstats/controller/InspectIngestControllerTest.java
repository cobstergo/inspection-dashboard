package com.inspectstats.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.dto.BatchReportRequest;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.exception.GlobalExceptionHandler;
import com.inspectstats.service.InspectIngestService;

/**
 * InspectIngestController 单元测试 (standalone MockMvc)。
 *
 * <p>重点锁定「REST 路径与响应结构与 V1 保持一致」这一契约：端上上报程序不需要改造。</p>
 */
@ExtendWith(MockitoExtension.class)
class InspectIngestControllerTest {
    @Mock
    private InspectIngestService ingestService;

    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new InspectIngestController(ingestService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /api/v1/inspect/report — 路径不变，返回 track_id / recorded_at / is_duplicate")
    void shouldAcceptReport() throws Exception {
        when(ingestService.ingest(eq("client-bj-01"), eq("req-001"), any()))
                .thenReturn(new InspectIngestService.IngestResult("trk-req-001", "2026-09-20 18:30:00", false));

        mockMvc.perform(post("/api/v1/inspect/report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildRequest("disk_usage")))
                        .header("X-Request-ID", "req-001")
                        .header("X-Client-ID", "client-bj-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.track_id").value("trk-req-001"))
                .andExpect(jsonPath("$.data.recorded_at").value("2026-09-20 18:30:00"))
                .andExpect(jsonPath("$.data.is_duplicate").value(false));
    }

    @Test
    @DisplayName("POST /api/v1/inspect/report — 重复上报时 is_duplicate=true")
    void shouldMarkDuplicate() throws Exception {
        when(ingestService.ingest(any(), eq("req-dup"), any()))
                .thenReturn(new InspectIngestService.IngestResult("trk-req-dup", "2026-09-20 18:30:00", true));

        mockMvc.perform(post("/api/v1/inspect/report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildRequest("disk_usage")))
                        .header("X-Request-ID", "req-dup")
                        .header("X-Client-ID", "client-bj-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.is_duplicate").value(true))
                .andExpect(jsonPath("$.data.track_id").value("trk-req-dup"));
    }

    @Test
    @DisplayName("POST /api/v1/inspect/report — 缺少 X-Request-ID 返回 1001")
    void shouldRejectMissingRequestId() throws Exception {
        mockMvc.perform(post("/api/v1/inspect/report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildRequest("disk_usage"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    @DisplayName("POST /api/v1/inspect/report — 无 X-Client-ID 时回退到调用方 IP")
    void shouldFallbackToRemoteAddr() throws Exception {
        when(ingestService.ingest(any(), eq("req-no-client"), any()))
                .thenReturn(new InspectIngestService.IngestResult("trk-req-no-client", "2026-09-20 18:30:00", false));

        mockMvc.perform(post("/api/v1/inspect/report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildRequest("disk_usage")))
                        .header("X-Request-ID", "req-no-client"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    @DisplayName("POST /api/v1/inspect/report/batch — 路径不变，返回 total / success / failed / failures")
    void shouldAcceptBatchReport() throws Exception {
        when(ingestService.ingestBatch(eq("client-sh-01"), eq("batch-001"), any()))
                .thenReturn(new InspectIngestService.BatchResult(
                        3, 2, 1, List.of(Map.of("inspect_id", "insp-bad", "reason", "boom"))));

        BatchReportRequest batch = new BatchReportRequest();
        batch.setReports(List.of(buildRequest("disk_usage"), buildRequest("cpu_load"), buildRequest("bad_type")));

        mockMvc.perform(post("/api/v1/inspect/report/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(batch))
                        .header("X-Request-ID", "batch-001")
                        .header("X-Client-ID", "client-sh-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.success").value(2))
                .andExpect(jsonPath("$.data.failed").value(1))
                .andExpect(jsonPath("$.data.failures[0].inspect_id").value("insp-bad"));
    }

    @Test
    @DisplayName("POST /api/v1/inspect/report/batch — 缺少 X-Request-ID 返回 1001")
    void shouldRejectBatchMissingRequestId() throws Exception {
        BatchReportRequest batch = new BatchReportRequest();
        batch.setReports(List.of(buildRequest("disk_usage")));

        mockMvc.perform(post("/api/v1/inspect/report/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(batch)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    @DisplayName("上报报文被原样透传给 Service")
    void shouldPassRequestThrough() throws Exception {
        when(ingestService.ingest(any(), any(), any()))
                .thenReturn(new InspectIngestService.IngestResult("trk-x", "2026-09-20 18:30:00", false));

        mockMvc.perform(post("/api/v1/inspect/report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildRequest("disk_usage")))
                        .header("X-Request-ID", "req-pass")
                        .header("X-Client-ID", "client-bj-01"))
                .andExpect(status().isOk());

        ArgumentCaptor<ReportRequest> captor = ArgumentCaptor.forClass(ReportRequest.class);
        verify(ingestService).ingest(eq("client-bj-01"), eq("req-pass"), captor.capture());

        ReportRequest captured = captor.getValue();
        assertEquals("zhang.san", captured.getReporter().getUserId());
        assertEquals("disk_usage", captured.getInspectItem().getType());
        assertEquals(85, captured.getGeneration().getCodeLines());
    }

    /**
     * 构造一份合法的上报报文（字段值固定，只让 {@code type} 可变以便区分用例）。
     *
     * @param type 巡检类型编码，同时用作 {@code inspect_id} 的后缀
     * @return 可直接作为请求体序列化的上报报文
     */
    private ReportRequest buildRequest(String type) {
        ReportRequest.ReporterInfo reporter = new ReportRequest.ReporterInfo();
        reporter.setUserId("zhang.san");

        ReportRequest.InspectItemInfo item = new ReportRequest.InspectItemInfo();
        item.setInspectId("insp-" + type);
        item.setType(type);
        item.setTarget("web-server-01");
        item.setTargetFriendlyName("Web 服务器 01");
        item.setCategory("infrastructure");
        item.setOmrpAddress("http://10.0.1.50:8080");
        item.setResponsibilityArea("zhang.san");
        item.setParameters(Map.of("timeout", 30));

        ReportRequest.GenerationInfo generation = new ReportRequest.GenerationInfo();
        generation.setGeneratedAt("2026-09-20T18:30:00+08:00");
        generation.setCodeLines(85);
        generation.setTemplateName(type);
        generation.setTemplateVersion("V200R001");
        generation.setCliVersion("2.1.0");
        generation.setSourceIp("10.53.68.68");
        generation.setHostname("ops-bj-04");

        ReportRequest request = new ReportRequest();
        request.setReporter(reporter);
        request.setInspectItem(item);
        request.setGeneration(generation);
        return request;
    }
}

package com.inspectstats.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.cache.*;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.repository.InspectGenerationRecordRepository;
import com.inspectstats.service.InspectReportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(InspectReportController.class)
class InspectReportControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockBean private InspectReportService reportService;
    @MockBean private InspectGenerationRecordRepository recordRepo;
    @MockBean private RateLimiter rateLimiter;
    @MockBean private IdempotencyCache idempotencyCache;
    @MockBean private TypeDictCache typeDictCache;

    @BeforeEach
    void setUp() {
        when(reportService.report(anyString(), anyString(), any()))
                .thenReturn(new InspectReportService.ReportResult(
                        "trk-test-001", "2026-06-09T10:00:00", false));
    }

    @Test
    void shouldAcceptValidReport() throws Exception {
        String json = objectMapper.writeValueAsString(buildRequest());

        mockMvc.perform(post("/api/v1/inspect/report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .header("X-Request-ID", "req-test-001")
                        .requestAttr("clientId", "test-client"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.track_id").value("trk-test-001"));
    }

    @Test
    void shouldRejectMissingRequestId() throws Exception {
        String json = objectMapper.writeValueAsString(buildRequest());

        mockMvc.perform(post("/api/v1/inspect/report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .requestAttr("clientId", "test-client"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    void shouldRejectInvalidBody() throws Exception {
        mockMvc.perform(post("/api/v1/inspect/report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"invalid": true}")
                        .header("X-Request-ID", "req-001")
                        .requestAttr("clientId", "test-client"))
                .andExpect(jsonPath("$.code").value(1001));
    }

    private ReportRequest buildRequest() {
        ReportRequest req = new ReportRequest();
        ReportRequest.ReporterInfo r = new ReportRequest.ReporterInfo();
        r.setUserId("u1"); r.setDepartment("d"); r.setPdu("p");
        req.setReporter(r);
        ReportRequest.InspectItemInfo i = new ReportRequest.InspectItemInfo();
        i.setInspectId("ins-1"); i.setType("disk_usage"); i.setTarget("t");
        i.setCategory("infrastructure"); i.setOmrpAddress("http://a");
        i.setResponsibilityArea("u1");
        req.setInspectItem(i);
        ReportRequest.GenerationInfo g = new ReportRequest.GenerationInfo();
        g.setGeneratedAt("2026-06-09T10:00:00+08:00"); g.setCodeLines(32);
        req.setGeneration(g);
        return req;
    }
}

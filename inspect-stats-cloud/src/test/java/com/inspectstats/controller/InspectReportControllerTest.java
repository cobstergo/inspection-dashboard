package com.inspectstats.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.cache.*;
import com.inspectstats.dto.ReportRequest;
import com.inspectstats.mapper.InspectGenerationRecordMapper;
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
    @MockBean private InspectGenerationRecordMapper recordMapper;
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
                        .header("X-Request-ID", "test-req-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.track_id").value("trk-test-001"));
    }

    @Test
    void shouldRejectMissingRequestId() throws Exception {
        String json = objectMapper.writeValueAsString(buildRequest());

        mockMvc.perform(post("/api/v1/inspect/report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    private ReportRequest buildRequest() {
        ReportRequest.ReporterInfo reporter = new ReportRequest.ReporterInfo();
        reporter.setUserId("u1");
        reporter.setUserName("test");
        reporter.setTeam("t1");
        reporter.setDepartment("d1");
        reporter.setPdu("p1");

        ReportRequest.InspectItemInfo item = new ReportRequest.InspectItemInfo();
        item.setInspectId("i1");
        item.setType("disk_usage");
        item.setTarget("192.168.1.1");
        item.setCategory("infrastructure");
        item.setOmrpAddress("omrp://d");
        item.setResponsibilityArea("default");

        ReportRequest.GenerationInfo gen = new ReportRequest.GenerationInfo();
        gen.setGeneratedAt("2026-06-09T00:00:00Z");
        gen.setCodeLines(50);

        ReportRequest req = new ReportRequest();
        req.setReporter(reporter);
        req.setInspectItem(item);
        req.setGeneration(gen);
        return req;
    }
}

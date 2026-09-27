package com.inspectstats.controller;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.dto.QueryRequest;
import com.inspectstats.dto.QueryResponse;
import com.inspectstats.service.QueryService;

/**
 * QueryController 单元测试。
 */
@ExtendWith(MockitoExtension.class)
class QueryControllerTest {

    @Mock
    private QueryService queryService;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new QueryController(queryService))
                .build();
    }

    @Test
    @DisplayName("合法 SELECT — 返回查询结果")
    void shouldExecuteValidSelect() throws Exception {
        List<Map<String, Object>> rows =
                List.of(Map.of("user_id", "zhang.san", "cnt", 420L), Map.of("user_id", "li.si", "cnt", 385L));

        when(queryService.execute(anyString(), anyInt()))
                .thenReturn(QueryResponse.builder()
                        .columns(List.of("user_id", "cnt"))
                        .rows(rows)
                        .rowCount(2)
                        .executionTimeMs(15L)
                        .build());

        QueryRequest req = new QueryRequest();
        req.setSql("SELECT emp_no, COUNT(*) AS cnt FROM insp_submit_record GROUP BY emp_no ORDER BY cnt DESC");
        req.setMaxRows(20);

        mockMvc.perform(post("/api/v1/query/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.columns[0]").value("user_id"))
                .andExpect(jsonPath("$.data.row_count").value(2))
                .andExpect(jsonPath("$.data.rows[0].user_id").value("zhang.san"));
    }

    @Test
    @DisplayName("非法 SQL — 返回 2001 错误")
    void shouldRejectInvalidSql() throws Exception {
        when(queryService.execute(anyString(), anyInt())).thenThrow(new IllegalArgumentException("只允许 SELECT 查询语句"));

        QueryRequest req = new QueryRequest();
        req.setSql("DROP TABLE users");

        mockMvc.perform(post("/api/v1/query/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001))
                .andExpect(jsonPath("$.message").value("只允许 SELECT 查询语句"));
    }

    @Test
    @DisplayName("缺少 sql 字段 — 400 校验失败")
    void shouldRejectMissingSql() throws Exception {
        mockMvc.perform(post("/api/v1/query/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }
}

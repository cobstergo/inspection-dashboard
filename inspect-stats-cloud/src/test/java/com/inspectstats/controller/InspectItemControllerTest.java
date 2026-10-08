package com.inspectstats.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.inspectstats.common.PageResult;
import com.inspectstats.dto.InspectItemQueryRequest;
import com.inspectstats.dto.InspectItemResponse;
import com.inspectstats.exception.GlobalExceptionHandler;
import com.inspectstats.service.InspectItemService;

/**
 * InspectItemController 单元测试 (standalone MockMvc)。
 */
@ExtendWith(MockitoExtension.class)
class InspectItemControllerTest {
    @Mock
    private InspectItemService itemService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new InspectItemController(itemService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private InspectItemResponse sampleItem() {
        return InspectItemResponse.builder()
                .itemId("INS-WL-0012")
                .moduleCode("MOD-WL")
                .moduleName("无线网络")
                .itemNameCn("小区覆盖质量核查")
                .itemNameEn("Cell Coverage Check")
                .checkCategory("网络质量")
                .itemCategory("覆盖类")
                .versionRange("V200R002-V220R001")
                .productModel("NR800/NR2600")
                .productType("分布式")
                .omrpLink("https://omrp.example.com/insp/INS-WL-0012")
                .isPush(1)
                .onnetCostSeconds(2.6)
                .codeLines(2840)
                .isActive(1)
                .empNo("A10256")
                .empName("张伟")
                .deptName("覆盖优化组")
                .deptPath("网络产品线 > 无线产品部 > 无线研发中心")
                .deptPathFull("网络产品线 > 无线产品部 > 无线研发中心 > 无线接入二部 > 覆盖优化组")
                .submitTime("2026-09-19 17:46:19")
                .build();
    }

    @Test
    @DisplayName("GET /items — 返回分页明细（snake_case 字段）")
    void shouldReturnItems() throws Exception {
        when(itemService.queryItems(any(InspectItemQueryRequest.class)))
                .thenReturn(PageResult.of(20, 1, 20, List.of(sampleItem())));

        mockMvc.perform(get("/api/v1/items").param("page", "1").param("page_size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(20))
                .andExpect(jsonPath("$.data.page_size").value(20))
                .andExpect(jsonPath("$.data.records[0].item_id").value("INS-WL-0012"))
                .andExpect(jsonPath("$.data.records[0].module_name").value("无线网络"))
                .andExpect(jsonPath("$.data.records[0].is_push").value(1))
                .andExpect(jsonPath("$.data.records[0].onnet_cost_seconds").value(2.6))
                .andExpect(jsonPath("$.data.records[0].code_lines").value(2840))
                .andExpect(jsonPath("$.data.records[0].emp_no").value("A10256"))
                .andExpect(jsonPath("$.data.records[0].dept_path_full").exists())
                .andExpect(jsonPath("$.data.records[0].submit_time").value("2026-09-19 17:46:19"));
    }

    @Test
    @DisplayName("GET /items — 查询条件正确传递到 Service")
    void shouldPassQueryParameters() throws Exception {
        when(itemService.queryItems(any(InspectItemQueryRequest.class))).thenReturn(PageResult.of(0, 2, 10, List.of()));

        mockMvc.perform(get("/api/v1/items")
                        .param("product_type", "分布式")
                        .param("keyword", "覆盖")
                        .param("sort_by", "code_lines")
                        .param("sort_dir", "desc")
                        .param("page", "2")
                        .param("page_size", "10"))
                .andExpect(status().isOk());

        ArgumentCaptor<InspectItemQueryRequest> captor = ArgumentCaptor.forClass(InspectItemQueryRequest.class);
        verify(itemService).queryItems(captor.capture());
        InspectItemQueryRequest req = captor.getValue();

        assertEquals("分布式", req.getProductType());
        assertEquals("覆盖", req.getKeyword());
        assertEquals("code_lines", req.getSortBy());
        assertEquals("desc", req.getSortDir());
        assertEquals(2, req.getPage());
        assertEquals(10, req.getPageSize());
    }

    @Test
    @DisplayName("GET /items — 不传分页参数时沿用默认值 1 / 20，不会被绑成 0")
    void shouldKeepDefaultPagingWhenNotProvided() throws Exception {
        when(itemService.queryItems(any(InspectItemQueryRequest.class))).thenReturn(PageResult.of(0, 1, 20, List.of()));

        mockMvc.perform(get("/api/v1/items")).andExpect(status().isOk());

        ArgumentCaptor<InspectItemQueryRequest> captor = ArgumentCaptor.forClass(InspectItemQueryRequest.class);
        verify(itemService).queryItems(captor.capture());
        // 参数对象里的分页是包装类型，没传就是 null；若直接当成基本类型用会变成 0，
        // 而页码 0、每页 0 条都没有意义 —— 这里钉住「沿用 DTO 默认值」
        assertEquals(1, captor.getValue().getPage());
        assertEquals(20, captor.getValue().getPageSize());
    }

    @Test
    @DisplayName("GET /items/recent — 时间范围与排序传入 Service")
    void shouldReturnRecentItems() throws Exception {
        when(itemService.queryRecent(any(InspectItemQueryRequest.class)))
                .thenReturn(PageResult.of(1, 1, 20, List.of(sampleItem())));

        mockMvc.perform(get("/api/v1/items/recent")
                        .param("start_date", "2026-09-07")
                        .param("end_date", "2026-09-20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].submit_time").value("2026-09-19 17:46:19"));

        ArgumentCaptor<InspectItemQueryRequest> captor = ArgumentCaptor.forClass(InspectItemQueryRequest.class);
        verify(itemService).queryRecent(captor.capture());

        assertEquals("2026-09-07", captor.getValue().getStartDate());
        assertEquals("2026-09-20", captor.getValue().getEndDate());
    }

    @Test
    @DisplayName("GET /items — 非法日期格式返回 1001")
    void shouldRejectInvalidDate() throws Exception {
        when(itemService.queryRecent(any(InspectItemQueryRequest.class)))
                .thenThrow(new IllegalArgumentException("Invalid date format: '2026/09/07'. Expected yyyy-MM-dd"));

        mockMvc.perform(get("/api/v1/items/recent").param("start_date", "2026/09/07"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1001));
    }
}

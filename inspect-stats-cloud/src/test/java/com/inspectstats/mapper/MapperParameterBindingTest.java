package com.inspectstats.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.inspectstats.common.DateRanges;
import com.inspectstats.common.InspectVocabulary;
import com.inspectstats.common.RowValues;
import com.inspectstats.common.TimeRange;

/**
 * Mapper 层的真实 SQL 测试（跑在内存 SQLite 上）。
 *
 * <p><b>为什么必须有这一层</b>：其它测试要么 mock 掉 Mapper（Controller 测试），要么只加载
 * 上下文，**没有一条 SQL 被真正执行过**。而「入参抽成对象」这类改动恰恰只有真跑一次
 * 才能证明 —— 参数绑定失败在编译期完全看不出来，MyBatis 会在运行期抛
 * {@code There is no getter for property named ...}。</p>
 *
 * <p>本测试逐个方法调用被重构过的 Mapper，覆盖员工 UPSERT、部门回查、占位登记、
 * 所属部门更新、提交记录、区间计数与各类统计查询，确保 record 参数对象都能正确绑定。</p>
 */
@SpringBootTest
@ActiveProfiles("test")
class MapperParameterBindingTest {
    @Autowired
    private EmployeeMapper employeeMapper;

    @Autowired
    private InspectIngestMapper ingestMapper;

    @Autowired
    private InspectItemMapper itemMapper;

    @Autowired
    private OpReportMapper opReportMapper;

    /**
     * 生成一个带前缀的唯一 ID。
     *
     * <p>每个用例用独立 ID，避免相互干扰（内存库在同一次 Spring 上下文内是共享的）。</p>
     *
     * @param prefix ID 前缀，用于在断言失败时看出是哪类数据
     * @return 形如 {@code E-1a2b3c4d} 的唯一标识
     */
    private static String uniqueId(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    @DisplayName("employee UPSERT + 部门回查：参数对象能被 MyBatis 绑定")
    void shouldBindEmployeeParams() {
        String empNo = uniqueId("E");
        String deptId = uniqueId("D");
        String deptName = "测试部门-" + deptId;

        assertEquals(0, employeeMapper.countEmployee(empNo), "用例开始前不应存在该工号");

        employeeMapper.upsertEmployee(new EmployeeMapper.EmployeeParam(
                empNo, "张三", deptId, deptName, "zhang.san@example.com", "active", DateRanges.nowTimestamp()));
        assertEquals(1, employeeMapper.countEmployee(empNo), "参数对象里的字段没绑上就会插不进去");

        Map<String, Object> dept = employeeMapper.findDepartmentByEmpNo(empNo);
        assertNotNull(dept, "刚写入的员工应能查到所在部门");
        assertEquals(deptId, RowValues.optStr(dept, "dept_id").orElse(null));
        assertEquals(deptName, RowValues.optStr(dept, "dept_name").orElse(null));

        // 再 UPSERT 一次走 ON CONFLICT 的 UPDATE 分支：部门名称要跟着改
        employeeMapper.upsertEmployee(new EmployeeMapper.EmployeeParam(
                empNo, "张三（改名）", deptId, deptName + "-新", null, "active", DateRanges.nowTimestamp()));
        assertEquals(1, employeeMapper.countEmployee(empNo), "UPSERT 不应产生第二行");
        assertEquals(
                deptName + "-新",
                RowValues.optStr(employeeMapper.findDepartmentByEmpNo(empNo), "dept_name")
                        .orElse(null));
    }

    @Test
    @DisplayName("占位巡检项 + 所属部门更新 + 提交记录：参数对象能被 MyBatis 绑定")
    void shouldBindIngestParams() {
        String itemId = uniqueId("INS");
        String empNo = uniqueId("E");
        String requestId = uniqueId("req");
        String now = DateRanges.nowTimestamp();

        assertEquals(0, ingestMapper.countItem(itemId));

        ingestMapper.insertPlaceholderItem(new InspectIngestMapper.PlaceholderItemParam(
                itemId,
                "D-TEST",
                "测试部门",
                "占位巡检项",
                "V200R001",
                "http://omrp.example.com/1",
                InspectVocabulary.ITEM_STATUS_UNREGISTERED,
                now));
        assertEquals(1, ingestMapper.countItem(itemId), "占位记录没插进去说明参数没绑上");

        // 目录里已有该巡检项时应保持原样（ON CONFLICT DO NOTHING）
        ingestMapper.insertPlaceholderItem(new InspectIngestMapper.PlaceholderItemParam(
                itemId, "D-OTHER", "别的部门", "不该覆盖", "V999R999", null, "active", now));
        assertEquals(1, ingestMapper.countItem(itemId));

        // 所属部门更新：以最后一次上报人的部门为准
        assertEquals(
                1,
                ingestMapper.updateItemDepartment(new InspectIngestMapper.ItemDepartmentParam(itemId, "D-NEW", "新部门")),
                "更新命中一行说明 item_id 绑上了");
        Map<String, Object> item = itemMapper
                .queryItems(new InspectItemMapper.ItemQueryParam(
                        null, "%" + itemId.toLowerCase() + "%", null, null, "i.item_id", "ASC"))
                .get(0);
        assertEquals("D-NEW", RowValues.optStr(item, "dept_id").orElse(null));
        assertEquals("新部门", RowValues.optStr(item, "dept_name").orElse(null));

        int before = opReportMapper.countSubmitRecords();
        ingestMapper.insertSubmitRecord(new InspectIngestMapper.SubmitRecordParam(
                itemId,
                empNo,
                "http://omrp.example.com/1",
                "V200R001",
                InspectVocabulary.SUBMIT_TYPE_NEW,
                now,
                requestId));

        assertEquals(before + 1, opReportMapper.countSubmitRecords());
        assertEquals(1, ingestMapper.countSubmitByRequestId(requestId), "幂等判重依赖 remark 的绑定");
        assertEquals(1, ingestMapper.countSubmitByItem(itemId), "新增/更新口径依赖 item_id 的绑定");
    }

    @Test
    @DisplayName("区间计数：TimeRange 参数对象能被 MyBatis 绑定")
    void shouldBindTimeRangeParam() {
        String itemId = uniqueId("INS");
        String empNo = uniqueId("E");
        String now = DateRanges.nowTimestamp();

        ingestMapper.insertSubmitRecord(new InspectIngestMapper.SubmitRecordParam(
                itemId, empNo, null, "V1", InspectVocabulary.SUBMIT_TYPE_NEW, now, uniqueId("req")));

        // 用一个把「现在」包在中间的区间：绑定错了就会数不到
        TimeRange covering = new TimeRange(
                DateRanges.startOfDay(DateRanges.todayUtc().minusDays(1)),
                DateRanges.endOfDayExclusive(DateRanges.todayUtc()));
        assertTrue(opReportMapper.countSubmits(covering) >= 1, "区间内应至少有刚插入的这条");
        assertTrue(opReportMapper.countDistinctUsers(covering) >= 1);

        // 一个已经过去的空区间：绑定错了就可能数到东西
        TimeRange past = new TimeRange("2000-01-01 00:00:00", "2000-01-02 00:00:00");
        assertEquals(0, opReportMapper.countSubmits(past));
        assertEquals(0, opReportMapper.countDistinctUsers(past));
    }

    @Test
    @DisplayName("运营报告 UPSERT：OpsReportParam 能被 MyBatis 绑定")
    void shouldBindOpsReportParam() {
        String period = "T-" + UUID.randomUUID().toString().substring(0, 6);

        assertFalse(opReportMapper.findTargetUserCount(period).isPresent(), "新期间不应有报告行");

        opReportMapper.upsertComputed(
                new OpReportMapper.OpsReportParam(period, 7, 7, 3.9, 70.0, DateRanges.nowTimestamp()));

        Map<String, Object> row = opReportMapper.findAllNewestFirst().stream()
                .filter(r -> period.equals(String.valueOf(r.get("stat_period"))))
                .findFirst()
                .orElseThrow(() -> new AssertionError("UPSERT 后应能查到该期间"));
        assertEquals(7, ((Number) row.get("covered_user_count")).intValue());
        assertEquals(70.0, ((Number) row.get("coverage_rate")).doubleValue(), 1e-9);

        // 第二次 UPSERT 走 UPDATE 分支：coverageRate 传 null 时保留原值（COALESCE）
        opReportMapper.upsertComputed(
                new OpReportMapper.OpsReportParam(period, 8, 8, 4.0, null, DateRanges.nowTimestamp()));
        Map<String, Object> updated = opReportMapper.findAllNewestFirst().stream()
                .filter(r -> period.equals(String.valueOf(r.get("stat_period"))))
                .findFirst()
                .orElseThrow();
        assertEquals(8, ((Number) updated.get("covered_user_count")).intValue());
        assertEquals(70.0, ((Number) updated.get("coverage_rate")).doubleValue(), 1e-9, "算不出来时应保留原值");
        assertFalse(opReportMapper.findTargetUserCount(period).isPresent(), "目标是业务目标，自动统计不该写它");
    }

    @Test
    @DisplayName("明细与各统计查询：参数对象能被 MyBatis 绑定，动态条件不报错")
    void shouldBindQueryAndStatsParams() {
        String itemId = uniqueId("INS");
        String empNo = uniqueId("E");
        String deptName = "统计部门-" + itemId;
        String now = DateRanges.nowTimestamp();

        ingestMapper.insertPlaceholderItem(new InspectIngestMapper.PlaceholderItemParam(
                itemId, "D-STAT", deptName, "统计用巡检项", "V1", null, "active", now));
        ingestMapper.insertSubmitRecord(new InspectIngestMapper.SubmitRecordParam(
                itemId, empNo, null, "V1", InspectVocabulary.SUBMIT_TYPE_NEW, now, uniqueId("req")));

        TimeRange today = new TimeRange(
                DateRanges.startOfDay(DateRanges.todayUtc()), DateRanges.endOfDayExclusive(DateRanges.todayUtc()));

        // 明细查询：带关键字与排序（orderBy 是白名单解析出来的 SQL 片段）
        List<Map<String, Object>> items = itemMapper.queryItems(
                new InspectItemMapper.ItemQueryParam(null, "%统计用%", null, null, "i.item_id", "ASC"));
        assertTrue(items.stream().anyMatch(r -> itemId.equals(r.get("item_id"))), "按关键字应能查到自己插入的巡检项");
        assertTrue(
                items.stream()
                        .filter(r -> itemId.equals(r.get("item_id")))
                        .allMatch(r ->
                                deptName.equals(RowValues.optStr(r, "dept_name").orElse(null))),
                "明细行的 dept_name 应是巡检项自己的所属部门");

        // 部门维度：所属部门就在主表上，不再 JOIN 部门表
        assertEquals(
                1,
                itemMapper.statsByDepartment(null).stream()
                        .filter(r -> deptName.equals(RowValues.optStr(r, "name").orElse(null)))
                        .count(),
                "按所属部门分组应能数到自己那一组");
        assertTrue(RowValues.longOrZero(itemMapper.countDepartments(null), "cnt") >= 1, "至少这一个巡检项写了所属部门，部门数量应算得出来");

        // 三类统计：同一套参数对象喂给三个方法，任何一个绑定失败都会抛异常
        assertFalse(itemMapper
                .dailyUpdates(new InspectItemMapper.StatsRangeParam(today.start(), today.end(), null))
                .isEmpty());
        assertFalse(itemMapper
                .monthlyUpdates(new InspectItemMapper.StatsRangeParam(today.start(), today.end(), null))
                .isEmpty());
        assertFalse(itemMapper
                .topSubmitters(new InspectItemMapper.StatsRangeParam(today.start(), today.end(), null))
                .isEmpty());

        // 带产品类型筛选时走另一条 SQL 分支（多了 JOIN）
        assertTrue(
                itemMapper
                        .queryItems(new InspectItemMapper.ItemQueryParam("分布式", null, null, null, "i.item_id", "ASC"))
                        .stream()
                        .allMatch(r -> "分布式".equals(r.get("product_type"))));

        // 单参数方法照旧可用
        assertTrue(itemMapper.kpiTotals(null).containsKey("total_items"));
    }
}

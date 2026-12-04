package co.yixiang.yshop.module.order.controller.admin.workpayroll;

import co.yixiang.yshop.framework.common.util.json.JsonUtils;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.PayrollStatementDO;
import co.yixiang.yshop.module.order.service.workpayroll.PayrollStatementService;
import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.write.style.column.LongestMatchColumnWidthStyleStrategy;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** 导出已保存的工资及来源快照，不使用旧试算结果重算金额。 */
@RestController
@Validated
@RequiredArgsConstructor
public class PayrollStatementExportController {
    private final PayrollStatementService service;

    @GetMapping("/order/payroll-statements/export")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:report:query') and @ss.hasPermission('salary:report:export')")
    public void export(@RequestParam @Pattern(regexp="\\d{4}-(0[1-9]|1[0-2])") String month,
            @RequestParam(required=false) @Positive Long employeeId, HttpServletResponse response) throws IOException {
        var statements = service.exportStatements(month, employeeId);
        var summary = new ArrayList<List<Object>>();
        var statementRows = new ArrayList<List<Object>>();
        var daily = new ArrayList<List<Object>>();
        var work = new ArrayList<List<Object>>();
        var latest = new LinkedHashMap<Long, PayrollStatementDO>();
        var grouped = new LinkedHashMap<Long, List<PayrollStatementDO>>();
        for (var row : statements) {
            statementRows.add(Arrays.asList(row.getEmployeeName(), row.getMonth(), row.getRevision(), status(row.getStatus()),
                    row.getBaseAmount(), row.getTierAmount(), row.getRewardAmount(), row.getTotalAmount()));
            latest.merge(row.getEmployeeId(), row, (a, b) -> a.getRevision() > b.getRevision() ? a : b);
            grouped.computeIfAbsent(row.getEmployeeId(), key -> new ArrayList<>()).add(row);
        }
        for (var row : latest.values()) {
            var records = grouped.get(row.getEmployeeId());
            summary.add(Arrays.asList(row.getEmployeeName(), row.getMonth(),
                    records.stream().allMatch(s -> "FROZEN".equals(s.getStatus())) ? "已确认" : "含待确认金额",
                    sum(records, PayrollStatementDO::getBaseAmount), sum(records, PayrollStatementDO::getTierAmount),
                    sum(records, PayrollStatementDO::getRewardAmount), sum(records, PayrollStatementDO::getTotalAmount)));
            var snapshot = JsonUtils.parseTree(row.getSnapshot());
            for (var day : snapshot.path("daily")) {
                daily.add(Arrays.asList(row.getEmployeeName(), date(day, "statDate", java.time.LocalDate.class), row.getRevision(),
                        status(row.getStatus()), value(day, "workedHours"), value(day, "cupCount"),
                        value(day, "baseAmount"), value(day, "tierAmount"), value(day, "totalAmount")));
            }
            for (var attendance : snapshot.path("attendance")) {
                work.add(Arrays.asList(row.getEmployeeName(), date(attendance, "startTime", java.time.LocalDateTime.class),
                        date(attendance, "endTime", java.time.LocalDateTime.class), value(attendance, "hourlyRate")));
            }
        }
        try (var writer = EasyExcel.write(response.getOutputStream()).autoCloseStream(false)
                .registerWriteHandler(new LongestMatchColumnWidthStyleStrategy()).build()) {
            writer.write(summary, EasyExcel.writerSheet(0, "员工月汇总").head(head("员工", "营业月", "状态", "基础工资", "阶梯奖金", "社媒奖励", "合计")).build());
            writer.write(statementRows, EasyExcel.writerSheet(1, "工资单（补差为差额）").head(head("员工", "营业月", "版本", "状态", "基础工资", "阶梯奖金", "社媒奖励", "合计")).build());
            writer.write(daily, EasyExcel.writerSheet(2, "逐晚核算（最新快照）").head(head("员工", "营业日", "来源版本", "状态", "工时", "有效出杯", "基础工资", "阶梯奖金", "当晚工资合计")).build());
            writer.write(work, EasyExcel.writerSheet(3, "实际出勤（最新快照）").head(head("员工", "实际上班", "实际下班", "时薪")).build());
        }
        response.addHeader("Content-Disposition", "attachment;filename=" + URLEncoder.encode("工资与出杯-" + month + ".xlsx", StandardCharsets.UTF_8));
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    }

    private static List<List<String>> head(String... names) { return Arrays.stream(names).map(List::of).toList(); }
    private static java.math.BigDecimal sum(List<PayrollStatementDO> records,
            java.util.function.Function<PayrollStatementDO, java.math.BigDecimal> amount) {
        return records.stream().map(amount).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
    }
    private static String date(com.fasterxml.jackson.databind.JsonNode node, String key, Class<?> type) {
        var value = node.path(key);
        if (value.isMissingNode() || value.isNull()) return "待核对";
        if (value.isTextual()) return value.asText().replace('T', ' ');
        return JsonUtils.parseObject(value.toString(), type).toString().replace('T', ' ');
    }
    private static Object value(com.fasterxml.jackson.databind.JsonNode node, String key) {
        var value = node.path(key);
        return value.isNumber() ? value.decimalValue() : "待核对";
    }
    private static String status(String value) {
        return switch (value) { case "FROZEN" -> "已确认"; case "REVIEW" -> "待核对"; default -> "草稿（预计）"; };
    }
}

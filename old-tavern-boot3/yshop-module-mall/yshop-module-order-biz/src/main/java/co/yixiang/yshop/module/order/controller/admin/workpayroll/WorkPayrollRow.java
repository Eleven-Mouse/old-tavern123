package co.yixiang.yshop.module.order.controller.admin.workpayroll;

import com.alibaba.excel.annotation.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@ExcelIgnoreUnannotated
public class WorkPayrollRow {
    @ExcelProperty("营业月") private String month;
    @ExcelProperty("营业日") @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") private LocalDate statDate;
    @ExcelProperty("员工ID") private Long makerId;
    @ExcelProperty("确认出勤晚数") private Integer workDays;
    @ExcelProperty("确认工时（小时）") private BigDecimal workedHours;
    @ExcelProperty("实际完成杯数") private Integer cupCount;
    @ExcelProperty("已知工时工资") private BigDecimal knownBaseAmount;
    @ExcelProperty("基础工资（缺工时为空）") private BigDecimal baseAmount;
    @ExcelProperty("最高档奖金") private BigDecimal tierAmount;
    @ExcelProperty("应计合计（非发薪凭证）") private BigDecimal totalAmount;
    @ExcelProperty("待确认记录数") private Integer pendingRecords;
    @ExcelProperty("工时待核对营业晚数") private Integer missingAttendanceDays;
    @ExcelProperty("规则版本") private String ruleVersion = "ADMIN_HOURLY_06_V1";
    @ExcelIgnore private long workedSeconds;
}

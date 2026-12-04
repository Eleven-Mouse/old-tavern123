package co.yixiang.yshop.module.order.controller.admin.reporting;

import com.alibaba.excel.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@ExcelIgnoreUnannotated
public class PayrollRow {
    @ExcelProperty("营业月") private String month;
    @ExcelProperty("营业日") @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING,pattern="yyyy-MM-dd") private LocalDate statDate;
    @ExcelProperty("主调ID") private Long makerId;
    @ExcelProperty("出品晚数") private Integer workDays;
    @ExcelProperty("实际完成杯数") private Integer cupCount;
    @ExcelProperty("基础薪酬试算") private BigDecimal baseAmount;
    @ExcelProperty("阶梯奖金试算") private BigDecimal tierAmount;
    @ExcelProperty("封顶后试算合计（非发薪凭证）") private BigDecimal totalAmount;
}

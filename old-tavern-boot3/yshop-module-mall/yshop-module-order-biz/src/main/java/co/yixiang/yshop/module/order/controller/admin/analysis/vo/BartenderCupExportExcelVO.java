package co.yixiang.yshop.module.order.controller.admin.analysis.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class BartenderCupExportExcelVO {
    @ExcelProperty("营业日") private LocalDate statDate;
    @ExcelProperty("主调 ID") private Long makerId;
    @ExcelProperty("出杯数") private Integer cupCount;
    @ExcelProperty("基础薪酬") private BigDecimal baseAmount;
    @ExcelProperty("阶梯奖金") private BigDecimal tierAmount;
    @ExcelProperty("当日应发") private BigDecimal totalAmount;
}

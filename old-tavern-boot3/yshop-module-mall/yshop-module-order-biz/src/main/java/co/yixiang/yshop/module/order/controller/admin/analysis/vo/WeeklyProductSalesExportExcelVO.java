package co.yixiang.yshop.module.order.controller.admin.analysis.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class WeeklyProductSalesExportExcelVO {
    @ExcelProperty("单品") private String productName;
    @ExcelProperty("本周销量") private Integer quantity;
    @ExcelProperty("上周销量") private Integer lastWeekQuantity;
    @ExcelProperty("环比（%）") private BigDecimal weekOnWeek;
}

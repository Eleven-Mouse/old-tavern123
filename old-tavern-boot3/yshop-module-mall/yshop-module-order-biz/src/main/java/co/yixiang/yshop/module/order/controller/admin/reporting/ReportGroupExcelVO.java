package co.yixiang.yshop.module.order.controller.admin.reporting;

import com.alibaba.excel.annotation.*;
import co.yixiang.yshop.module.order.service.accounting.DineSalesReportService;
import lombok.Data;
import java.math.BigDecimal;

@Data
@ExcelIgnoreUnannotated
public class ReportGroupExcelVO {
    @ExcelProperty("对象ID") private Long id;
    @ExcelProperty("名称") private String name;
    @ExcelProperty("匹配订单数") private Long orderCount;
    @ExcelProperty("份数") private Integer quantity;
    @ExcelProperty("计杯商品数量（非出品事件）") private Integer cupCount;
    @ExcelProperty("分摊实收") private BigDecimal salesAmount;
    @ExcelProperty("成本快照合计（缺失则留空）") private BigDecimal costAmount;
    @ExcelProperty("参考销售毛利（缺失则留空）") private BigDecimal grossProfit;
    @ExcelProperty("成本缺失明细数") private Long missingCostLines;
    @ExcelProperty("实收无法分摊明细数") private Long unallocatedLines;
    @ExcelProperty("前7日对应区间份数") private Integer previousQuantity;
    @ExcelProperty("匹配订单平均实收") private BigDecimal averageAmount;
    @ExcelProperty("下单高峰小时") private Integer peakHour;
    @ExcelProperty("消费会员数（去重，非绑定次数）") private Long customerCount;
    @ExcelProperty("区间匹配订单中的实际绑定操作次数") private Long bindingEventCount;

    public static ReportGroupExcelVO from(DineSalesReportService.Group group,Integer previous){
        var row=new ReportGroupExcelVO();var sum=group.summary();row.setId(group.id());row.setName(group.name());row.setOrderCount(sum.orderCount());row.setQuantity(sum.quantity());row.setCupCount(sum.cupCount());
        row.setSalesAmount(sum.salesAmount());row.setCostAmount(sum.costAmount());row.setGrossProfit(sum.grossProfit());row.setMissingCostLines(sum.missingCostLines());row.setUnallocatedLines(sum.unallocatedLines());row.setPreviousQuantity(previous);row.setAverageAmount(group.averageAmount());row.setPeakHour(group.peakHour());row.setCustomerCount(group.customerCount());row.setBindingEventCount(group.bindingEventCount());return row;
    }
}

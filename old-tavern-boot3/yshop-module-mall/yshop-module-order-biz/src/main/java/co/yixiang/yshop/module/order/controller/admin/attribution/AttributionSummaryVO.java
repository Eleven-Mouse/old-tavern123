package co.yixiang.yshop.module.order.controller.admin.attribution;

import com.alibaba.excel.annotation.*;
import lombok.Data;
import java.math.BigDecimal;

@Data
@ExcelIgnoreUnannotated
public class AttributionSummaryVO {
    @ExcelProperty("归属员工ID") private Long employeeId;
    @ExcelProperty("区间首次绑定新客数") private Long newClients;
    @ExcelProperty("区间消费顾客数（去重）") private Long consumingMembers;
    @ExcelProperty("有效订单数（含分桌订单）") private Long orderCount;
    @ExcelProperty("归属有效消费金额") private BigDecimal amount;
    @ExcelProperty("已知金额小计") private BigDecimal knownAmount;
    @ExcelProperty("跨营业日复购顾客数（去重）") private Long repeatMembers;
    @ExcelProperty("复购订单数（含分桌订单）") private Long repeatOrders;
    @ExcelProperty("复购金额") private BigDecimal repeatAmount;
    @ExcelProperty("金额待核对订单数") private Long unknownAmountOrders;
}

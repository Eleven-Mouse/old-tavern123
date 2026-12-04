package co.yixiang.yshop.module.order.controller.admin.reporting;

import com.alibaba.excel.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@ExcelIgnoreUnannotated
public class SalesLine {
    @ExcelProperty("订单内部ID") private Long orderId;
    @ExcelProperty("点单批次ID") private Long batchId;
    @ExcelProperty("业务订单号") private String orderNo;
    @ExcelProperty("下单时间") private LocalDateTime createTime;
    @ExcelProperty("桌台ID") private Long tableId;
    @ExcelProperty("桌号") private String tableCode;
    @ExcelProperty("服务员ID") private Long serverId;
    @com.fasterxml.jackson.annotation.JsonIgnore private Long memberId;
    @ExcelProperty("明细ID") private Long itemId;
    @ExcelProperty("商品ID") private Long productId;
    @ExcelProperty("商品名称") private String title;
    @ExcelProperty("规格") private String spec;
    @ExcelProperty("份数") private Integer quantity;
    @ExcelProperty("销售单价") private BigDecimal price;
    private BigDecimal settledAmount;
    @ExcelProperty("结账金额来源") private String amountSource;
    @ExcelProperty("品类快照") private String categoryId;
    @ExcelProperty("单位快照") private String unitName;
    @ExcelProperty("单位成本快照") private BigDecimal unitCost;
    @ExcelProperty("商品原价金额") private BigDecimal originalAmount;
    @ExcelProperty("分摊实收") private BigDecimal salesAmount;
    @ExcelProperty("明细成本") private BigDecimal costAmount;
    @ExcelProperty("参考销售毛利") private BigDecimal grossProfit;
    @ExcelProperty("数据说明") private String dataNote;
}

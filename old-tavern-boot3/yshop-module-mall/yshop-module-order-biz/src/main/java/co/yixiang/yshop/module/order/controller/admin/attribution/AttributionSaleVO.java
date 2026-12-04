package co.yixiang.yshop.module.order.controller.admin.attribution;

import com.alibaba.excel.annotation.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@ExcelIgnoreUnannotated
public class AttributionSaleVO {
    @ExcelProperty("业务订单号") private String orderNo;
    @ExcelProperty("归属员工ID") private Long employeeId;
    @ExcelProperty("本单服务员工ID") private Long actualServerId;
    @ExcelProperty("顾客代号") private String memberReference;
    @ExcelProperty("原始下单营业日") @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") private LocalDate businessDate;
    @ExcelProperty("首绑营业日") @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") private LocalDate boundDate;
    @ExcelProperty("有效消费金额") private BigDecimal amount;
    @ExcelProperty("金额来源") private String amountSource;
    @ExcelProperty("个人跨日复购") private Boolean repeatPurchase;
}

package co.yixiang.yshop.module.order.controller.admin.dineorder.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class DineManageExcelVO {
    @ExcelProperty("订单号") private String orderId;
    @ExcelProperty("门店") private String shopName;
    @ExcelProperty("桌号") private String tableCode;
    @ExcelProperty("状态") private String state;
    @ExcelProperty("订单金额（含改价、抹零）") private BigDecimal totalPrice;
    @ExcelProperty("券抵扣") private BigDecimal voucherAmount;
    @ExcelProperty("权益抵扣") private BigDecimal giftAmount;
    @ExcelProperty("应收金额") private BigDecimal payable;
    @ExcelProperty("支付方式") private String payType;
    @ExcelProperty("创建时间") private LocalDateTime createTime;
    @ExcelProperty("结账时间") private LocalDateTime payTime;
}

package co.yixiang.yshop.module.order.controller.admin.dineorder.vo;

import com.alibaba.excel.annotation.ExcelIgnoreUnannotated;
import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@ExcelIgnoreUnannotated
public class DineReceiptRespVO {
    @ExcelProperty("订单号") private String orderId;
    @ExcelProperty("门店") private String shopName;
    @ExcelProperty("桌号") private String tableCode;
    @ExcelProperty("已确认收款金额") private BigDecimal amount;
    @ExcelProperty("支付方式") private String payTypeLabel;
    @ExcelProperty("到账时间") private LocalDateTime paidTime;
    @ExcelProperty("线下确认人ID") private Long operatorId;
    @ExcelProperty("金额来源") private String amountSource;
    private String payType;
}

package co.yixiang.yshop.module.order.controller.admin.dineorder.vo;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class DineReceiptSummaryVO {
    private Long count;
    private BigDecimal amount;
    private BigDecimal offlineAmount;
    private BigDecimal wechatAmount;
    private BigDecimal alipayAmount;
}

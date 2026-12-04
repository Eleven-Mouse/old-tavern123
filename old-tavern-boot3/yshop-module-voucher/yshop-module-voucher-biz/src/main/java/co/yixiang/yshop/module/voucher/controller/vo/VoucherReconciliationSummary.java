package co.yixiang.yshop.module.voucher.controller.vo;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class VoucherReconciliationSummary {
    private Long recordCount;
    private Long pendingCount;
    private BigDecimal pendingAmount;
    private Long redeemLogCount;
    private BigDecimal redeemLogAmount;
    private Long cancelLogCount;
    private BigDecimal cancelLogAmount;
}

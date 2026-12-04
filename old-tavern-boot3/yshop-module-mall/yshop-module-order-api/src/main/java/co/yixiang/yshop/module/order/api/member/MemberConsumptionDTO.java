package co.yixiang.yshop.module.order.api.member;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class MemberConsumptionDTO {
    private Long orderId;
    private String orderNo;
    private String shopName;
    private String tableCode;
    private LocalDateTime consumedAt;
    private BigDecimal paidAmount;
    private String amountSource;
    /** 沿用统计模块的明细数量口径，含赠饮、不含已退明细。 */
    private Long cupCount;
    private BigDecimal discountAmount;
    private BigDecimal promotionAmount;
    private BigDecimal couponAmount;
    private BigDecimal voucherAmount;
}

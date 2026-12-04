package co.yixiang.yshop.module.voucher.controller.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class VoucherReconciliationRow {
    private Long id;
    private Long voucherCheckId;
    @JsonIgnore private String voucherCode;
    private String platform;
    private String productName;
    private BigDecimal voucherAmount;
    private Integer verifyStatus;
    private Long orderId;
    private String orderNo;
    private Long shopId;
    private String tableCode;
    private String tableSource;
    private Integer action;
    private BigDecimal amount;
    private Integer beforeStatus;
    private Integer afterStatus;
    private Long operatorId;
    private String reason;
    private String platformRequestId;
    private LocalDateTime createTime;
    private String associationNote;

    public String getVoucherCodeMasked() {
        if (voucherCode == null) return "主档缺失";
        return voucherCode.length() < 5 ? "****" : voucherCode.substring(0, 2) + "****" + voucherCode.substring(voucherCode.length() - 2);
    }

    public String getResultLabel() {
        if (action == null) return "未知流水";
        return switch (action) {
            case 1 -> "预校验（未抵扣）";
            case 2 -> "核销流水（未留存平台凭证）";
            case 3 -> "撤销流水（未留存平台凭证）";
            case 4 -> "补验证流水（需核对）";
            case 5 -> "待平台核对（未抵扣）";
            default -> "未知流水";
        };
    }
}

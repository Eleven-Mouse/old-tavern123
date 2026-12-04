package co.yixiang.yshop.module.voucher.controller.vo;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;

@Data public class VoucherCheckReqVO {
    @NotBlank private String voucherCode;
    /** 为空或 auto 时依据券码前缀识别。 */ private String platform;
    @NotNull private Long orderId; private Long tableSessionId;
    @NotNull @DecimalMin(value = "0.01") private BigDecimal amount;
    @NotBlank private String requestId;
}

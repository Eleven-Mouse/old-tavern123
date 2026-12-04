package co.yixiang.yshop.module.voucher.controller.vo;
import jakarta.validation.constraints.*;
import lombok.Data;
@Data public class VoucherCancelReqVO { @NotNull private Long redeemLogId; @NotBlank private String reason; @NotBlank private String requestId; }

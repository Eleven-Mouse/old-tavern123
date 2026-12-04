package co.yixiang.yshop.module.member.controller.admin.benefit.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class MemberGiftCreateReqVO {
    @jakarta.validation.constraints.Pattern(regexp = "[A-Za-z0-9_-]{8,64}") private String requestId;
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull private Long memberId;
    @Schema(description = "活动赠送/老板赠送/消费回馈", requiredMode = Schema.RequiredMode.REQUIRED) @NotNull @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(3) private Integer source;
    @NotNull @DecimalMin("0.01") @jakarta.validation.constraints.Digits(integer = 8, fraction = 2) private BigDecimal amount;
    @NotNull @Future private LocalDateTime expireTime;
    @NotBlank @jakarta.validation.constraints.Size(max = 200) private String reason;
}

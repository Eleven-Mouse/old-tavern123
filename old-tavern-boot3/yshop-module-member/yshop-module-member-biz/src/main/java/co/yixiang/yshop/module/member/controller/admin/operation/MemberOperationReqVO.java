package co.yixiang.yshop.module.member.controller.admin.operation;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class MemberOperationReqVO {
    @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,40}") private String requestId;
    @NotNull @Positive private Long memberId;
    @NotBlank @Pattern(regexp = "OPEN|RENEW|ADJUST|GIFT") private String action;
    @NotNull @Min(0) private Integer version;
    private Long levelId;
    @DecimalMin("0.01") @DecimalMax("1") @Digits(integer = 1, fraction = 4) private BigDecimal discount;
    private LocalDateTime expireTime;
    @NotNull private Boolean permanent;
    @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) private BigDecimal paidAmount;
    @Size(max = 100) private String receipt;
    @NotNull private Boolean receiptConfirmed;
    @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) private BigDecimal giftAmount;
    private LocalDateTime giftExpireTime;
    @NotNull @Min(0) @Max(100000000) private Long points;
    private LocalDateTime pointsExpireTime;
    private Long drinkConfigId;
    @NotNull @Min(0) @Max(10000) private Integer drinkQuantity;
    private LocalDateTime drinkExpireTime;
    @NotBlank @Size(max = 200) private String reason;
    @NotNull @Size(max = 20) private List<@NotBlank @Size(max = 30) String> tags;
    @NotNull @Size(max = 20) private List<@NotBlank @Size(max = 30) String> publicTags;
}

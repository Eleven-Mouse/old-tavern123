package co.yixiang.yshop.module.order.controller.admin.dineorder.vo;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;

@Data
public class DineManageOperationVO {
    @NotBlank @Pattern(regexp = "REFUND|GIFT|PRICE|ROUND")
    private String op;
    private Long itemId;
    @DecimalMin("0.00") @DecimalMax("999999.99") @Digits(integer = 6, fraction = 2)
    private BigDecimal price;
    @NotBlank @Size(max = 200)
    private String reason;
    @NotNull @Min(0)
    private Integer expectedVersion;
    @NotBlank @Pattern(regexp = "[a-zA-Z0-9-]{16,64}")
    private String requestId;
}

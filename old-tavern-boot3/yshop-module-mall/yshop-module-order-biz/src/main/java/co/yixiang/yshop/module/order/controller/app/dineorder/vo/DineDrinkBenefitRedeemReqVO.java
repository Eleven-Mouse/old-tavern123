package co.yixiang.yshop.module.order.controller.app.dineorder.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DineDrinkBenefitRedeemReqVO {
    @NotNull private Long itemId;
    @NotNull private Long configId;
    @NotBlank private String requestId;
}

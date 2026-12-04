package co.yixiang.yshop.module.order.controller.app.dineorder.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DineCheckoutReqVO {
    @NotBlank private String orderId;
    @NotNull private Long tableId;
    @NotBlank private String tableSessionToken;
    private String payType;
    private String platform;
    private String wxCode;
}

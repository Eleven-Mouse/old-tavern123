package co.yixiang.yshop.module.order.controller.app.dineorder.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DineOrderConfirmPaymentReqVO {
    @NotNull private Integer expectedVersion;
    @NotBlank private String requestId;
}

package co.yixiang.yshop.module.order.controller.app.dineorder.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DineOrderItemOpReqVO {
    @NotNull private Long itemId;
    /** REFUND/GIFT/EXCHANGE/REMARK */
    @NotBlank private String op;
    /** 审计用途，可空；免确认流程下不再强制填写 */
    private String reason;
    private Long newProductId;
    private String newSpec;
    private String remark;
    @NotBlank private String requestId;
}

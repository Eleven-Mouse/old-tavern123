package co.yixiang.yshop.module.order.controller.app.dineorder.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class StaffBindMemberReqVO {
    @NotNull @Positive private Long memberId;
    @NotNull private Integer expectedVersion;
    @NotBlank private String requestId;
}

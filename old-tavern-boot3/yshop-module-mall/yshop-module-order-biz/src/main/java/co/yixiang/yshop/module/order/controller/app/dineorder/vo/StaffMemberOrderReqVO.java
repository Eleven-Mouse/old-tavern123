package co.yixiang.yshop.module.order.controller.app.dineorder.vo;

import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

/** 员工确认会员身份后提交，会员信息不混入顾客下单契约。 */
@Getter
@Setter
public class StaffMemberOrderReqVO extends AppOrderParam {
    @NotNull
    @Positive
    private Long memberId;

    @Override
    @NotNull
    @Positive
    public Long getTableId() { return super.getTableId(); }

    @Override
    @NotBlank
    public String getRequestId() { return super.getRequestId(); }
}

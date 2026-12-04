package co.yixiang.yshop.module.order.controller.app.dineorder;

import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DineBenefitOrderReqVO extends AppOrderParam {
    @NotNull(message = "请选择是否使用赠送额度")
    private Boolean useGift;
}

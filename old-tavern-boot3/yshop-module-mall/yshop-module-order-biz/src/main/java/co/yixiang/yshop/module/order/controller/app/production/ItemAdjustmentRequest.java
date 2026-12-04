package co.yixiang.yshop.module.order.controller.app.production;

import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderItemOpReqVO;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 兼容新增：锁定服务员看到的桌台和订单版本，不改变旧改单请求。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ItemAdjustmentRequest extends DineOrderItemOpReqVO {
    @NotNull private Integer expectedVersion;
    @NotNull private Long expectedTableId;
}

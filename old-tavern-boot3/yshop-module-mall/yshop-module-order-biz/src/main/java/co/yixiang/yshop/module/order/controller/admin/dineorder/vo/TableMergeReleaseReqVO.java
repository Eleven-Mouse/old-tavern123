package co.yixiang.yshop.module.order.controller.admin.dineorder.vo;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 整桌搬迁式并桌，双方营业会话必须与员工确认时一致。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class TableMergeReleaseReqVO extends TableOperationReqVO {
    @NotNull @Positive private Long expectedSourceSessionId;
    @NotNull @Positive private Long expectedTargetSessionId;
}

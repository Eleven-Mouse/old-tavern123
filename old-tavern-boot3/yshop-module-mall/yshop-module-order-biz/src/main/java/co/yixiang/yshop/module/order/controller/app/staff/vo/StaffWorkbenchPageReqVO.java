package co.yixiang.yshop.module.order.controller.app.staff.vo;

import co.yixiang.yshop.framework.common.pojo.PageParam;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class StaffWorkbenchPageReqVO extends PageParam {
    @NotNull
    private View view = View.TODAY;

    public enum View { TODAY, PENDING, SETTLED }
}

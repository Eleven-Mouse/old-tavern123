package co.yixiang.yshop.module.order.controller.admin.attribution;

import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class AttributionQueryVO extends ReportQueryVO {
    @Positive private Long employeeId;
}

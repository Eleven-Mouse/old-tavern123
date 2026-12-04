package co.yixiang.yshop.module.order.controller.admin.analysis.vo;

import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 单品畅销/滞销榜筛选条件。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductRankQueryReqVO extends OrderAnalysisQueryReqVO {

    /** hot：畅销榜；slow：滞销榜。 */
    @Pattern(regexp = "hot|slow", message = "榜单类型只能是 hot 或 slow")
    private String rankType = "hot";
}

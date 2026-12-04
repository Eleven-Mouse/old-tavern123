package co.yixiang.yshop.module.order.controller.admin.dineorder.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 管理工作台的当天堂食聚合数据。 */
@Data
public class DineDashboardRespVO {
    /** 已确认线下到账的金额。 */
    private BigDecimal turnover = BigDecimal.ZERO;
    private long orderCount;
    private long activeTableCount;
    private long producingCount;
    private long waitSettlementCount;
}

package co.yixiang.yshop.module.order.controller.admin.dineorder.vo;

import co.yixiang.yshop.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DineOrderPageReqVO extends PageParam {
    private Integer orderState;
    private Long tableId;
    private String tableCode;
}

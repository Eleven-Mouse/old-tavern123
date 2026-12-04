package co.yixiang.yshop.module.order.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 堂食订单状态机，和旧商城 OrderStatusEnum 完全隔离。 */
@Getter
@AllArgsConstructor
public enum DineOrderStateEnum {
    PENDING_CONFIRM(10, "待确认"), ORDERED(20, "已下单"), MAKING(30, "制作中"),
    READY(40, "已出品"), SERVED(50, "已上桌"), WAIT_SETTLEMENT(60, "待结账"),
    SETTLED(70, "已结账"), CANCELED(-10, "已取消"), REFUNDED(-20, "退单"), MERGED(-30, "已并入");

    private final Integer value;
    private final String desc;
}

package co.yixiang.yshop.module.store.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 桌台状态枚举
 */
@Getter
@AllArgsConstructor
public enum TableStatusEnum {

    EMPTY(0, "空台"),
    OPENED(1, "已开台"),
    ORDERED(2, "已下单"),
    MAKING(3, "制作中"),
    SERVED(4, "已出品部分上桌"),
    WAIT_SETTLE(5, "待结账"),
    SETTLED(6, "已结账");

    private Integer value;
    private String desc;
}

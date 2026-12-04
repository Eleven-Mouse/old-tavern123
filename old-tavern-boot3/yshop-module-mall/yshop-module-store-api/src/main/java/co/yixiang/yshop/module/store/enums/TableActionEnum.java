package co.yixiang.yshop.module.store.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 桌台操作类型枚举
 */
@Getter
@AllArgsConstructor
public enum TableActionEnum {

    OPEN(1, "开台"),
    CHANGE(2, "换桌"),
    MERGE(3, "并桌"),
    SPLIT(4, "分桌"),
    CLEAR(5, "清台"),
    RESET_QR(6, "重置桌码");

    private Integer value;
    private String desc;
}

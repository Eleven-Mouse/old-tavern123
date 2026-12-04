package co.yixiang.yshop.module.voucher.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum VoucherPlatformEnum {
    DOUYIN("douyin"), DIANPING("dianping"), MEITUAN("meituan"), OTHER("other");
    private final String value;
    public static VoucherPlatformEnum of(String value) {
        for (VoucherPlatformEnum item : values()) if (item.value.equalsIgnoreCase(value)) return item;
        return OTHER;
    }
}

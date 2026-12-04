package co.yixiang.yshop.module.order.enums;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DineOrderStateEnumTest {

    @Test
    void shouldKeepDineOrderStateValuesStable() {
        assertEquals(10, DineOrderStateEnum.PENDING_CONFIRM.getValue());
        assertEquals(70, DineOrderStateEnum.SETTLED.getValue());
        assertEquals(-10, DineOrderStateEnum.CANCELED.getValue());
        assertEquals(-20, DineOrderStateEnum.REFUNDED.getValue());
        assertEquals(-30, DineOrderStateEnum.MERGED.getValue());
        assertEquals(10, DineOrderStateEnum.values().length);
        assertTrue(Arrays.stream(DineOrderStateEnum.values()).noneMatch(state -> state.getValue() == 0));
    }
}

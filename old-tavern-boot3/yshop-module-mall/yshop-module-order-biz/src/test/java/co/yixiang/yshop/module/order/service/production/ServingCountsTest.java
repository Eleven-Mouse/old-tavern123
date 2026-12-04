package co.yixiang.yshop.module.order.service.production;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ServingCountsTest {
    @Test void oneReadyCupCanBeServedWithoutWaitingForOtherCups() {
        var before = ServingCounts.of(1, 0);
        assertEquals(1, before.waiting());
        var after = before.serve(1);
        assertEquals(1, after.served());
        assertEquals(0, after.waiting());
    }

    @Test void cannotServeMoreThanTheReadyUnservedQuantity() {
        var counts = ServingCounts.of(3, 1);
        assertEquals(2, counts.waiting());
        assertEquals(3, counts.serve(2).served());
        assertThrows(ServiceException.class, () -> counts.serve(3));
        assertThrows(ServiceException.class, () -> counts.serve(0));
        assertThrows(ServiceException.class, () -> counts.serve(-1));
    }

    @Test void unknownOrInconsistentHistoryIsNotAssumedToBeZero() {
        assertThrows(ServiceException.class, () -> ServingCounts.of(1, null));
        assertThrows(ServiceException.class, () -> ServingCounts.of(1, 2));
        assertThrows(ServiceException.class, () -> ServingCounts.of(-1, 0));
        assertThrows(ServiceException.class, () -> ServingCounts.of(1, -1));
    }
}

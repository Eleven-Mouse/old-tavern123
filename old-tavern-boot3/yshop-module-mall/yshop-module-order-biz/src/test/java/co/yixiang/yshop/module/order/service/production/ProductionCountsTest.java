package co.yixiang.yshop.module.order.service.production;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProductionCountsTest {
    @Test void partialBatches_shouldPreserveTotalAndKeepUnstartedCupsPending() {
        ProductionCounts initial = ProductionCounts.of(3, 0, 0);
        ProductionCounts started = initial.move("START", 2);
        assertEquals(new ProductionCounts(1, 2, 0), started);
        ProductionCounts finished = started.move("READY", 1);
        assertEquals(new ProductionCounts(1, 1, 1), finished);
        assertEquals(3, finished.pending() + finished.making() + finished.ready());
    }
    @Test void overproductionOrUnstartedCompletion_shouldBeRejected() {
        ProductionCounts count = ProductionCounts.of(3, 1, 1);
        assertThrows(ServiceException.class, () -> count.move("START", 2));
        assertThrows(ServiceException.class, () -> count.move("READY", 2));
        assertThrows(ServiceException.class, () -> count.move("READY", 0));
        assertThrows(ServiceException.class, () -> count.move("OTHER", 1));
    }
    @Test void refundedQuantity_shouldClampVisibleCountsWithoutNegativePending() {
        assertEquals(new ProductionCounts(0, 0, 1), ProductionCounts.of(1, 2, 3));
        assertEquals(new ProductionCounts(0, 0, 0), ProductionCounts.of(0, 2, 3));
    }
}

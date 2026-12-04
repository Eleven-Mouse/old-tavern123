package co.yixiang.yshop.module.order.service.dineorder;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class ConsumptionLotteryRulesTest {
    @Test
    void thresholdHasNoSixPersonLimit() {
        for (int count = 1; count <= 6; count++) {
            assertEquals(new BigDecimal("98.00").multiply(BigDecimal.valueOf(count)), ConsumptionLotteryRules.threshold(count));
        }
        assertEquals(new BigDecimal("9800.00"), ConsumptionLotteryRules.threshold(100));
        assertThrows(IllegalArgumentException.class, () -> ConsumptionLotteryRules.threshold(-1));
    }

    @Test
    void eligibleCustomersAreDistinctAndRequireAnActiveBatchWithItems() {
        var batches = List.of(new ConsumptionLotteryRules.Batch(1L, 10L, 50),
                new ConsumptionLotteryRules.Batch(2L, 10L, 50), new ConsumptionLotteryRules.Batch(3L, 0L, 50),
                new ConsumptionLotteryRules.Batch(4L, 20L, 50), new ConsumptionLotteryRules.Batch(5L, 30L, -10));
        var items = List.of(new ConsumptionLotteryRules.Item(1L, 1), new ConsumptionLotteryRules.Item(2L, 2),
                new ConsumptionLotteryRules.Item(3L, 1), new ConsumptionLotteryRules.Item(4L, 0),
                new ConsumptionLotteryRules.Item(5L, 1));
        assertEquals(Set.of(10L), ConsumptionLotteryRules.eligibleMembers(batches, items));
    }

    @Test
    void thresholdAndDeadlineIncludeOnlyTheSpecifiedBoundaries() {
        assertFalse(ConsumptionLotteryRules.meetsThreshold(new BigDecimal("97.99"), 1));
        assertTrue(ConsumptionLotteryRules.meetsThreshold(new BigDecimal("98.00"), 1));
        assertFalse(ConsumptionLotteryRules.meetsThreshold(BigDecimal.ZERO, 0));
        var confirmed = LocalDateTime.of(2026, 11, 2, 12, 0);
        assertTrue(ConsumptionLotteryRules.beforeDeadline(confirmed, confirmed));
        assertTrue(ConsumptionLotteryRules.beforeDeadline(confirmed, confirmed.plusMinutes(10).minusNanos(1)));
        assertFalse(ConsumptionLotteryRules.beforeDeadline(confirmed, confirmed.plusMinutes(10)));
        assertFalse(ConsumptionLotteryRules.beforeDeadline(confirmed, confirmed.minusNanos(1)));
    }

    @Test
    void eachPrizeOccupiesItsSpecifiedShareOfRandomValues() {
        Map<BigDecimal, Long> counts = IntStream.range(0, 100).mapToObj(ConsumptionLotteryRules::prizeForRoll)
                .collect(Collectors.groupingBy(value -> value, Collectors.counting()));
        assertEquals(Map.of(new BigDecimal("8.88"), 55L, new BigDecimal("12.88"), 25L,
                new BigDecimal("18.88"), 15L, new BigDecimal("28.88"), 5L), counts);
        assertThrows(IllegalArgumentException.class, () -> ConsumptionLotteryRules.prizeForRoll(-1));
        assertThrows(IllegalArgumentException.class, () -> ConsumptionLotteryRules.prizeForRoll(100));
    }
}

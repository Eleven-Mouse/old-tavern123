package co.yixiang.yshop.module.order.service.dineorder;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** 消费抽奖的门槛和中奖金额规则。 */
final class ConsumptionLotteryRules {
    private static final BigDecimal PER_CUSTOMER = new BigDecimal("98.00");
    private static final SecureRandom RANDOM = new SecureRandom();

    private ConsumptionLotteryRules() {}

    static BigDecimal threshold(int customerCount) {
        if (customerCount < 0) throw new IllegalArgumentException("有效顾客人数不能为负数");
        return PER_CUSTOMER.multiply(BigDecimal.valueOf(customerCount));
    }

    record Item(Long batchId, Integer quantity) {}
    record Batch(Long id, Long memberId, Integer state) {}

    static Set<Long> eligibleMembers(List<Batch> batches, List<Item> items) {
        Set<Long> validBatches = items.stream().filter(item -> item.batchId() != null
                && item.quantity() != null && item.quantity() > 0).map(Item::batchId).collect(Collectors.toSet());
        return batches.stream().filter(batch -> batch.memberId() != null && batch.memberId() > 0
                && batch.state() != null && batch.state() > 0 && validBatches.contains(batch.id()))
                .map(Batch::memberId).collect(Collectors.toSet());
    }

    static boolean meetsThreshold(BigDecimal received, int customerCount) {
        return received != null && customerCount > 0 && received.compareTo(threshold(customerCount)) >= 0;
    }

    static boolean beforeDeadline(LocalDateTime confirmedAt, LocalDateTime now) {
        return confirmedAt != null && now != null && !now.isBefore(confirmedAt)
                && now.isBefore(confirmedAt.plusMinutes(10));
    }

    static BigDecimal draw() {
        return prizeForRoll(RANDOM.nextInt(100));
    }

    static BigDecimal prizeForRoll(int roll) {
        if (roll < 0 || roll >= 100) throw new IllegalArgumentException("抽奖随机数超出范围");
        if (roll < 55) return new BigDecimal("8.88");
        if (roll < 80) return new BigDecimal("12.88");
        if (roll < 95) return new BigDecimal("18.88");
        return new BigDecimal("28.88");
    }
}

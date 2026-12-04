package co.yixiang.yshop.module.member.api.benefit;

import java.math.BigDecimal;

/** 堂食批次促销抵扣；调用方必须持有桌台锁并在同一事务内调用。 */
public interface MemberBatchGiftApi {
    BigDecimal consume(Long memberId, Long orderId, Long batchId, BigDecimal maximum);
    BigDecimal retain(Long memberId, Long orderId, Long batchId, BigDecimal maximum, Long operatorId);
    /** 并桌整批迁移时保留原权益来源，只调整其当前主单归属。 */
    default void reassignOrder(Long sourceOrderId, Long targetOrderId) {}
}

package co.yixiang.yshop.module.member.api.benefit;

import java.util.List;

/** 会员赠饮权益；与人工赠饮及促销额度分离。 */
public interface MemberDrinkBenefitApi {
    List<DrinkBenefit> available(Long memberId, Long orderId, Long productId);

    void redeem(Long memberId, Long orderId, Long productId, Long configId, Long operatorId, String productName);

    default void redeem(Long memberId, Long orderId, Long productId, Long grantId, Long operatorId, String productName, String requestId, Long batchId) {
        redeem(memberId, orderId, productId, grantId, operatorId, productName);
    }

    default void returnForCancellation(Long orderId, Long batchId) {}
    default void attachItem(String requestId, Long itemId) {}
    default void returnForItem(Long orderId, Long itemId) {}
    default void reassignOrder(Long sourceOrderId, Long targetOrderId) {}
    default void reassignItem(Long sourceOrderId, Long targetOrderId, Long sourceBatchId,
                              Long targetBatchId, Long sourceItemId, Long targetItemId) {}
    default boolean hasUsage(Long orderId, Long itemId) { return false; }

    record DrinkBenefit(Long id, String name) {}
}

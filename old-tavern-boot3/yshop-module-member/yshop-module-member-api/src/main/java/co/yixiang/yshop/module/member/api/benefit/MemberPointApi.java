package co.yixiang.yshop.module.member.api.benefit;

/** 兑礼积分：仅供同库事务调用，不用于餐饮支付。 */
public interface MemberPointApi {
    void lockAccount(Long memberId);
    Long consume(Long memberId, long points, String requestId, String reason, Long operatorId);
    void refund(Long memberId, Long debitId, String requestId, String reason, Long operatorId);
}

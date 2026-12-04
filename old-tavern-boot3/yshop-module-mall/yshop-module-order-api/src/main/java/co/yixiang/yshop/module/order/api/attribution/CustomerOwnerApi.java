package co.yixiang.yshop.module.order.api.attribution;

/** 同库事务中读取会员当前永久归属；需要稳定快照时须先锁定会员。 */
public interface CustomerOwnerApi {
    record Owner(Long shopId, Long employeeId, String employeeName) {}
    Owner findOwner(Long memberId);
}

package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderConfirmPaymentReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderItemOpReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineDrinkBenefitRedeemReqVO;
import co.yixiang.yshop.module.member.api.benefit.MemberDrinkBenefitApi;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderStateReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineTableSettlementReqVO;

import java.util.Map;
import java.util.List;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorderstatus.StoreOrderStatusDO;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.DineOrderPageReqVO;

public interface DineOrderService {
    void advanceState(Long orderId, Long operatorId, DineOrderStateReqVO reqVO);
    void operateItem(Long orderId, Long operatorId, DineOrderItemOpReqVO reqVO);
    List<MemberDrinkBenefitApi.DrinkBenefit> availableDrinkBenefits(Long orderId, Long itemId);
    void redeemDrinkBenefit(Long orderId, Long operatorId, DineDrinkBenefitRedeemReqVO reqVO);
    Map<String, Object> settlementPreview(Long orderId);
    Map<String, Object> tableSettlementPreview(Long tableId);
    Map<String, Object> getStaffSnapshot(Long orderId);
    Map<String, Object> getStaffTableSnapshot(Long tableId);
    void confirmOfflinePayment(Long orderId, Long operatorId, DineOrderConfirmPaymentReqVO reqVO);
    void confirmTableOfflinePayment(Long tableId, Long operatorId, DineTableSettlementReqVO reqVO);
    void confirmOnlinePayment(String orderNo, String payType, java.math.BigDecimal paidAmount);
    void publishOrderSync(Long orderId);
    int markTimeoutOrders(int timeoutMinutes);
    int remindWaitSettlementOrders(int timeoutMinutes);
    PageResult<StoreOrderDO> getPage(DineOrderPageReqVO reqVO);
    List<StoreOrderStatusDO> getOperationLogs(Long orderId);
}

package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.store.api.setting.OfflinePaymentCodeApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OfflinePaymentCodeQueryService {
    private final StoreOrderMapper orders;
    private final OfflinePaymentCodeApi codes;

    public String getForOrder(Long orderId) {
        StoreOrderDO order = orders.selectById(orderId);
        if (order == null || !Integer.valueOf(1).equals(order.getDineType())) {
            throw new ServiceException(404, "堂食订单不存在");
        }
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        if (shopId != null && shopId > 0 && !shopId.equals(order.getShopId())) {
            throw new ServiceException(403, "不能查看其他门店的收款码");
        }
        return codes.getCode(order.getShopId());
    }
}

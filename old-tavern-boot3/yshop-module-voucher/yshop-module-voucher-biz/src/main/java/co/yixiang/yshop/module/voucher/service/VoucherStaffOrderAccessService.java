package co.yixiang.yshop.module.voucher.service;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.system.api.permission.PermissionApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class VoucherStaffOrderAccessService {
    private final VoucherRegistrationMapper orders;
    private final PermissionApi permissions;

    public void requireOrder(LoginUser user, Long orderId) {
        if (user == null || !Integer.valueOf(2).equals(user.getUserType())) throw new ServiceException(403,"仅员工可登记平台券");
        Long shop = orders.orderShop(orderId);
        if (shop == null || user.getShopId() != null && user.getShopId() > 0 && !Objects.equals(shop,user.getShopId())) {
            throw new ServiceException(403,"无权访问该订单");
        }
        if (!permissions.hasAnyPermissions(user.getId(),"order:dine-order:query-all") && !Objects.equals(user.getId(),orders.orderServer(orderId))) {
            throw new ServiceException(403,"只能为本人订单登记平台券");
        }
    }
}

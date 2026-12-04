package co.yixiang.yshop.module.order.service.accounting;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.store.api.storeshop.StoreShopApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 员工侧门店范围解析；单店模式下员工未绑店铺且未指定门店时，回退到系统内唯一店铺。 */
@Service
@RequiredArgsConstructor
public class StaffShopScope {
    private final StoreShopApi shops;

    public Long resolve(Long requested) {
        var user = SecurityFrameworkUtils.getLoginUser();
        if (user == null || !UserTypeEnum.ADMIN.getValue().equals(user.getUserType()))
            throw new ServiceException(403, "仅员工可查看报表");
        Long allowed = user.getShopId();
        if (allowed != null && allowed > 0) {
            if (requested != null && !allowed.equals(requested))
                throw new ServiceException(403, "不能查看其他门店报表");
            return allowed;
        }
        if (requested != null && requested > 0) return requested;
        return shops.requireSingleShopId();
    }
}

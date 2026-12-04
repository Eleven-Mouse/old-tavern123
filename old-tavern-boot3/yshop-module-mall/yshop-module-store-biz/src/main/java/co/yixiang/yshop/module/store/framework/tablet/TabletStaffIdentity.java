package co.yixiang.yshop.module.store.framework.tablet;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.system.api.oauth2.OAuth2TokenApi;
import co.yixiang.yshop.module.system.api.permission.PermissionApi;
import co.yixiang.yshop.module.store.service.tablet.TabletStoreScope;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TabletStaffIdentity {
    private final OAuth2TokenApi tokens;
    private final PermissionApi permissions;
    private final TabletStoreScope scope;

    public Long requireShop(String token) {
        var user = tokens.checkAccessToken(token);
        if (user == null || !UserTypeEnum.ADMIN.getValue().equals(user.getUserType())
                || !permissions.hasAnyPermissions(user.getUserId(), "order:dine-order:query")
                || !permissions.hasAnyPermissions(user.getUserId(), "order:dine-order:query-all")
                || !permissions.hasAnyPermissions(user.getUserId(), "order:dine-order:production")) {
            throw new ServiceException(403, "员工没有平板访问权限");
        }
        return scope.tableShopId();
    }
}

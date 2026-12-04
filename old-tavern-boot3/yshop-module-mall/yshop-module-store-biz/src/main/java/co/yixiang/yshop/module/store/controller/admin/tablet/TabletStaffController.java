package co.yixiang.yshop.module.store.controller.admin.tablet;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.store.service.tablet.TabletSnapshot;
import co.yixiang.yshop.module.store.service.tablet.TabletSnapshotService;
import co.yixiang.yshop.module.store.service.tablet.TabletStoreScope;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/tablet/staff")
@RequiredArgsConstructor
public class TabletStaffController {
    private final TabletSnapshotService snapshots;
    private final TabletStoreScope scope;

    @GetMapping("/overview")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query') and @ss.hasPermission('order:dine-order:query-all') and @ss.hasPermission('order:dine-order:production')")
    public CommonResult<TabletSnapshot> overview() {
        var user = SecurityFrameworkUtils.getLoginUser();
        if (user == null || !UserTypeEnum.ADMIN.getValue().equals(user.getUserType())) {
            throw new ServiceException(403, "仅员工可访问出品屏");
        }
        return success(snapshots.snapshotForShop(scope.tableShopId()));
    }
}

package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.store.api.table.TableLookupApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 员工旧订单入口的资源校验，不影响顾客结账和内部任务。 */
@Service
@RequiredArgsConstructor
public class StaffDineOrderAccessService {
    private final StoreOrderMapper orders;
    private final TableLookupApi tables;
    @jakarta.annotation.Resource
    private co.yixiang.yshop.module.system.api.permission.PermissionApi permissions;
    @jakarta.annotation.Resource private co.yixiang.yshop.module.store.api.table.TableRuntimeApi runtime;

    public void requireOrder(Long orderId) {
        requireStaff();
        var order = orders.selectById(orderId);
        if (order == null || !Integer.valueOf(1).equals(order.getDineType()) || order.getTableId() == null) {
            throw new ServiceException(404, "堂食订单不存在");
        }
        requireShop(order.getShopId());
        if (!canReadAll() && !java.util.Objects.equals(order.getServerId(), SecurityFrameworkUtils.getLoginUserId())) {
            throw new ServiceException(403, "只能查看本人代客下单的订单");
        }
    }

    public boolean canReadAll() {
        requireStaff();
        return permissions.hasAnyPermissions(SecurityFrameworkUtils.getLoginUserId(), "order:dine-order:query-all");
    }

    public void requireTableOrders(Long tableId) {
        requireTable(tableId);
        if (canReadAll()) return;
        for (var order : activeOrders(tableId)) requireOrder(order.getId());
    }

    public java.util.List<Long> visibleActiveOrders(Long tableId) {
        requireTable(tableId);
        boolean all = canReadAll();
        return activeOrders(tableId).stream().filter(o -> all || java.util.Objects.equals(o.getServerId(), SecurityFrameworkUtils.getLoginUserId()))
                .map(co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO::getId).toList();
    }

    public void requireSubmission(Long tableId, boolean adding) {
        requireTable(tableId);
        runtime.lockTableGroup(tableId);
        if ((adding || !activeOrders(tableId, true).isEmpty()) && !permissions.hasAnyPermissions(
                SecurityFrameworkUtils.getLoginUserId(), "order:dine-order:add-items")) {
            throw new ServiceException(403, "当前账号没有加单权限");
        }
        if (adding) requireTableOrders(tableId);
    }

    private java.util.List<co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO> activeOrders(Long tableId) {
        return activeOrders(tableId, false);
    }

    private java.util.List<co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO> activeOrders(Long tableId, boolean lock) {
        Long primaryTableId = runtime.resolvePrimaryTableId(tableId);
        if (primaryTableId == null) primaryTableId = tableId;
        return orders.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO>()
                .eq(co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO::getTableId, primaryTableId)
                .eq(co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO::getDineType, 1)
                .between(co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO::getOrderState, 10, 60).last(lock, "FOR UPDATE"));
    }

    public void requireTable(Long tableId) {
        requireStaff();
        Long shopId = tables.getShopId(tableId);
        if (shopId == null) throw new ServiceException(404, "桌台不存在");
        requireShop(shopId);
    }

    public void requireStaff() {
        var user = SecurityFrameworkUtils.getLoginUser();
        if (user == null || !UserTypeEnum.ADMIN.getValue().equals(user.getUserType())) {
            throw new ServiceException(403, "仅员工可访问订单");
        }
    }

    private void requireShop(Long shopId) {
        Long staffShopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        if (staffShopId != null && staffShopId > 0 && !staffShopId.equals(shopId)) {
            throw new ServiceException(403, "不能访问其他门店的订单或桌台");
        }
    }
}

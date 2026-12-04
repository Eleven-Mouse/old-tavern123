package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.util.json.JsonUtils;
import co.yixiang.yshop.framework.datapermission.core.annotation.DataPermission;
import co.yixiang.yshop.framework.websocket.core.sender.WebSocketMessageAuthorization;
import co.yixiang.yshop.framework.websocket.core.util.WebSocketFrameworkUtils;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.system.api.permission.PermissionApi;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import java.util.Map;
import java.util.Objects;

@Component
@RequiredArgsConstructor
@DataPermission(enable = false)
public class StaffOrderMessageAuthorization implements WebSocketMessageAuthorization {
    private final AdminUserApi users;
    private final PermissionApi permissions;
    private final StoreOrderMapper orders;

    @Override
    public boolean canReceive(WebSocketSession session, String type, String content) {
        var login = WebSocketFrameworkUtils.getLoginUser(session);
        if (login == null || !UserTypeEnum.ADMIN.getValue().equals(login.getUserType())) return true;
        var user = users.getUser(login.getId());
        if (user == null || !Integer.valueOf(0).equals(user.getStatus())) {
            try { session.close(CloseStatus.POLICY_VIOLATION); } catch (java.io.IOException ignored) { }
            return false;
        }
        if (!"order-sync".equals(type) && !"operation-alert".equals(type)) return true;
        if (!permissions.hasAnyPermissions(login.getId(), "order:dine-order:query")) return false;
        Map<?, ?> message = JsonUtils.parseObject(content, Map.class);
        Object id = message.get("orderId");
        if (id == null) return false;
        var order = orders.selectById(Long.valueOf(id.toString()));
        if (order == null || (login.getShopId() != null && login.getShopId() > 0 && !Objects.equals(login.getShopId(), order.getShopId()))) return false;
        return permissions.hasAnyPermissions(login.getId(), "order:dine-order:query-all") || Objects.equals(login.getId(), order.getServerId());
    }
}

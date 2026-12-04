package co.yixiang.yshop.module.order.controller;

import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.order.controller.admin.dineorder.ConsumptionLotteryAdminController;
import co.yixiang.yshop.module.order.controller.app.dineorder.AppConsumptionLotteryController;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class ConsumptionLotteryPermissionTest {
    @Test void customerEndpointsRequireLoginAndAdminRequiresOrderAndMemberPermissions() {
        for (var name : new String[] { "page", "draw" }) {
            var method = Arrays.stream(AppConsumptionLotteryController.class.getDeclaredMethods())
                    .filter(item -> item.getName().equals(name)).findFirst().orElseThrow();
            assertNotNull(method.getAnnotation(PreAuthenticated.class));
        }
        var method = Arrays.stream(ConsumptionLotteryAdminController.class.getDeclaredMethods())
                .filter(item -> item.getName().equals("page")).findFirst().orElseThrow();
        String permission = method.getAnnotation(PreAuthorize.class).value();
        assertTrue(permission.contains("order:dine-order:query-all"));
        assertTrue(permission.contains("member:user:query"));
    }
}

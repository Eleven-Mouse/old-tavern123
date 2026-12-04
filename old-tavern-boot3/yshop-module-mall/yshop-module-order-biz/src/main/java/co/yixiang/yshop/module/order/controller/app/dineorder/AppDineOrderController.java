package co.yixiang.yshop.module.order.controller.app.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import co.yixiang.yshop.module.order.controller.app.order.vo.AppStoreOrderQueryVo;
import co.yixiang.yshop.module.order.service.storeorder.AppStoreOrderService;
import co.yixiang.yshop.module.store.service.table.AppTableService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.annotation.security.PermitAll;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static co.yixiang.yshop.module.order.enums.ErrorCodeConstants.PARAM_ERROR;

@Tag(name = "用户 APP - 堂食订单")
@RestController
@RequestMapping("/dine-order")
@RequiredArgsConstructor
public class AppDineOrderController {
    /** 订单表 uid 非空；0 仅表示未绑定会员的桌码顾客。 */
    private static final long ANONYMOUS_USER_ID = 0L;

    private final AppStoreOrderService appStoreOrderService;
    private final AppTableService appTableService;

    @PostMapping("/submit")
    @PreAuthenticated
    @Operation(summary = "堂食下单")
    public CommonResult<Map<String, Object>> submit(@RequestBody @Valid AppOrderParam param) {
        validateRequestId(param);
        appTableService.validateSession(param.getTableId(), param.getTableSessionToken());
        if (param.getPayType() == null || param.getPayType().isBlank()) {
            param.setPayType("offline");
        }
        Map<String, Object> result = appStoreOrderService.createDineOrder(getLoginUserId(), param);
        appTableService.attachSessionOrder(param.getTableSessionToken(), param.getTableId());
        return success(result);
    }

    @PostMapping("/guest/submit")
    @PermitAll
    @Operation(summary = "顾客桌码免手机号下单")
    public CommonResult<Map<String, Object>> guestSubmit(@RequestBody @Valid AppOrderParam param) {
        validateRequestId(param);
        appTableService.validateSession(param.getTableId(), param.getTableSessionToken());
        param.setOrderType("desk");
        param.setCouponId(null);
        param.setPayType("offline");
        param.setMobile(null);
        Long userId = getLoginUserId();
        Map<String, Object> result = appStoreOrderService.createDineOrder(
                userId == null ? ANONYMOUS_USER_ID : userId, param);
        appTableService.attachSessionOrder(param.getTableSessionToken(), param.getTableId());
        return success(result);
    }

    @GetMapping("/guest/current")
    @PermitAll
    @Operation(summary = "顾客查询当前桌台进行中订单")
    public CommonResult<AppStoreOrderQueryVo> guestCurrent(@RequestParam Long tableId,
                                                            @RequestParam String tableSessionToken) {
        appTableService.validateSession(tableId, tableSessionToken);
        return success(appStoreOrderService.getCurrentDineOrder(tableId));
    }

    @GetMapping("/guest/detail")
    @PermitAll
    @Operation(summary = "顾客查询本桌订单详情")
    public CommonResult<AppStoreOrderQueryVo> guestDetail(@RequestParam String orderId,
                                                           @RequestParam Long tableId,
                                                           @RequestParam String tableSessionToken) {
        appTableService.validateSession(tableId, tableSessionToken);
        AppStoreOrderQueryVo order = appStoreOrderService.getDineOrderByTable(orderId, tableId);
        if (order == null) {
            throw exception(PARAM_ERROR);
        }
        return success(order);
    }

    @PostMapping("/add-items")
    @PreAuthenticated
    @Operation(summary = "堂食加单")
    public CommonResult<Map<String, Object>> addItems(@RequestBody @Valid AppOrderParam param) {
        validateRequestId(param);
        appTableService.validateSession(param.getTableId(), param.getTableSessionToken());
        return success(appStoreOrderService.addItems(getLoginUserId(), param));
    }

    @GetMapping("/state")
    @PreAuthenticated
    @Operation(summary = "查询堂食订单状态")
    public CommonResult<Integer> state(@RequestParam String orderId) {
        return success(appStoreOrderService.getDineState(orderId, getLoginUserId()));
    }

    @GetMapping("/list")
    @PreAuthenticated
    @Operation(summary = "我的堂食订单列表")
    @Parameters({
            @Parameter(name = "scope", description = "范围：0 当前订单 / 1 历史订单", example = "0"),
            @Parameter(name = "page", description = "页码,默认为1", example = "1"),
            @Parameter(name = "limit", description = "页大小,默认为10", example = "10")
    })
    public CommonResult<List<AppStoreOrderQueryVo>> list(
            @RequestParam(value = "scope", defaultValue = "0") int scope,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "limit", defaultValue = "10") int limit) {
        return success(appStoreOrderService.dineOrderList(getLoginUserId(), scope, page, limit));
    }

    private void validateRequestId(AppOrderParam param) {
        if (param.getRequestId() == null || param.getRequestId().isBlank()) {
            throw exception(PARAM_ERROR);
        }
    }
}

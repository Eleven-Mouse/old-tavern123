package co.yixiang.yshop.module.order.controller.app.staff;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.TableOperationReqVO;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.TableMergeReleaseReqVO;
import co.yixiang.yshop.module.order.service.dineorder.StaffDineOrderAccessService;
import co.yixiang.yshop.module.order.service.dineorder.TableOperationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/** 员工端桌台操作：复用后台桌台迁移服务（requestId 幂等 + stateVersion 乐观锁 + 结账锁），补员工身份与本店校验。 */
@RestController
@RequestMapping("/staff/dine-order/table-operation")
@RequiredArgsConstructor
public class StaffTableOperationController {
    private final TableOperationService operations;
    private final StaffDineOrderAccessService access;

    @PostMapping("/merge-and-release")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:table-op')")
    public CommonResult<Long> mergeAndRelease(@Valid @RequestBody TableMergeReleaseReqVO req) {
        access.requireTable(req.getSourceTableId());
        access.requireTable(req.getTargetTableId());
        return success(operations.mergeAndRelease(req, getLoginUserId()));
    }

    public record ClearRequest(@jakarta.validation.constraints.NotNull Long tableId,
                               @jakarta.validation.constraints.NotNull Long expectedSessionId,
                               @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 64) String requestId) {}

    @PostMapping("/clear-v2")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:table-op')")
    public CommonResult<Boolean> clear(@Valid @RequestBody ClearRequest req) {
        access.requireTable(req.tableId());
        operations.clear(req, getLoginUserId());
        return success(true);
    }

    @GetMapping("/preview")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:table-op')")
    public CommonResult<Map<String, Object>> preview(@RequestParam("tableId") Long tableId) {
        access.requireTable(tableId);
        return success(operations.staffPreview(tableId));
    }

    @PostMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:table-op')")
    public CommonResult<Long> operate(@Valid @RequestBody TableOperationReqVO reqVO) {
        // 服务员端开放换桌/并桌/分桌；VO @Pattern 已限定 action，服务端再做幂等、乐观锁与结账锁校验
        access.requireTable(reqVO.getSourceTableId());
        access.requireTable(reqVO.getTargetTableId());
        return success(operations.operateV2(reqVO, getLoginUserId()));
    }
}

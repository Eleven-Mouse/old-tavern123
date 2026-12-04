package co.yixiang.yshop.module.order.controller.admin.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.TableOperationReqVO;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.TableMergeReleaseReqVO;
import co.yixiang.yshop.module.order.service.dineorder.TableOperationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/dine-order/table-operation")
@RequiredArgsConstructor
public class TableOperationController {
    private final TableOperationService service;

    @PostMapping("/merge-and-release")
    @PreAuthorize("@ss.hasPermission('store:table:operate')")
    public CommonResult<Long> mergeAndRelease(@Valid @RequestBody TableMergeReleaseReqVO req) {
        return success(service.mergeAndRelease(req, getLoginUserId()));
    }

    @GetMapping("/preview")
    @PreAuthorize("@ss.hasPermission('store:table:operate')")
    public CommonResult<Map<String, Object>> preview(@RequestParam Long tableId) {
        return success(service.preview(tableId));
    }

    @GetMapping("/v2/preview")
    @PreAuthorize("@ss.hasPermission('store:table:operate')")
    public CommonResult<Map<String, Object>> previewV2(@RequestParam Long tableId) {
        return success(service.previewV2(tableId));
    }

    @PostMapping
    @PreAuthorize("@ss.hasPermission('store:table:operate')")
    public CommonResult<Long> operate(@Valid @RequestBody TableOperationReqVO req) {
        return success(service.operate(req, getLoginUserId()));
    }

    @PostMapping("/v2")
    @PreAuthorize("@ss.hasPermission('store:table:operate')")
    public CommonResult<Long> operateV2(@Valid @RequestBody TableOperationReqVO req) {
        return success(service.operateV2(req, getLoginUserId()));
    }
}

package co.yixiang.yshop.module.store.controller.app.table;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import org.springframework.security.access.prepost.PreAuthorize;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.store.controller.admin.table.vo.TableOperateReqVO;
import co.yixiang.yshop.module.store.controller.app.table.vo.AppTableVO;
import co.yixiang.yshop.module.store.controller.app.table.vo.StaffTableClearReqVO;
import co.yixiang.yshop.module.store.enums.TableActionEnum;
import co.yixiang.yshop.module.store.service.table.AppTableService;
import co.yixiang.yshop.module.store.service.table.TableService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

/** 员工端桌台快照；与顾客扫桌码接口隔离。 */
@RestController
@RequestMapping("/staff/table")
public class StaffTableController {
    @Resource private AppTableService appTableService;
    @Resource private TableService tableService;

    @GetMapping("/list")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:query')")
    public CommonResult<List<AppTableVO>> list(@RequestParam(value = "shopId", required = false) Long shopId) {
        Long staffShopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        if (staffShopId != null && staffShopId > 0) {
            if (shopId != null && !staffShopId.equals(shopId)) {
                throw new ServiceException(403, "不能查看其他门店的桌台");
            }
            shopId = staffShopId;
        }
        return success(appTableService.getTableList(shopId));
    }

    /** 员工清台：复用清台服务（存在未结束订单时服务端拒绝），补本店校验。 */
    @PostMapping("/clear")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:dine-order:table-op')")
    public CommonResult<Boolean> clear(@Valid @RequestBody StaffTableClearReqVO reqVO) {
        Long staffShopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        var table = tableService.getTable(reqVO.getTableId());
        if (table == null) throw new ServiceException(404, "桌台不存在");
        Long shopId = table.getShopId();
        if (staffShopId != null && staffShopId > 0 && !staffShopId.equals(shopId)) {
            throw new ServiceException(403, "不能清台其他门店的桌台");
        }
        TableOperateReqVO operate = new TableOperateReqVO();
        operate.setAction(TableActionEnum.CLEAR.getValue());
        operate.setTableId(reqVO.getTableId());
        operate.setReason(reqVO.getReason());
        tableService.operate(operate);
        return success(true);
    }
}

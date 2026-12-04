package co.yixiang.yshop.module.store.controller.admin.reservation;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.store.dal.dataobject.reservation.MemberReservationDO;
import co.yixiang.yshop.module.store.service.reservation.MemberReservationService;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController @RequestMapping("/store/reservation") public class MemberReservationController {
    @Resource private MemberReservationService service;
    @GetMapping("/page") @PreAuthorize("@ss.hasPermission('store:reservation:query')") public CommonResult<PageResult<MemberReservationDO>> page(@RequestParam(defaultValue = "1") Integer pageNo, @RequestParam(defaultValue = "10") Integer pageSize, @RequestParam(required = false) Long memberId, @RequestParam(required = false) Integer status) { return success(service.page(pageNo, pageSize, memberId, status)); }
    @PostMapping("/{id}/confirm") @PreAuthorize("@ss.hasPermission('store:reservation:operate')") public CommonResult<Boolean> confirm(@PathVariable Long id) { service.updateStatus(id, getLoginUserId(), 1, null); return success(true); }
    @PostMapping("/{id}/arrive") @PreAuthorize("@ss.hasPermission('store:reservation:operate')") public CommonResult<Boolean> arrive(@PathVariable Long id) { service.updateStatus(id, getLoginUserId(), 2, null); return success(true); }
    @PostMapping("/{id}/cancel") @PreAuthorize("@ss.hasPermission('store:reservation:operate')") public CommonResult<Boolean> cancel(@PathVariable Long id, @RequestParam String reason) { service.updateStatus(id, getLoginUserId(), 3, reason); return success(true); }
}

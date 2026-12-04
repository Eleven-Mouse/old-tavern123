package co.yixiang.yshop.module.store.controller.app.reservation;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.store.controller.app.reservation.vo.ReservationCreateReqVO;
import co.yixiang.yshop.module.store.dal.dataobject.reservation.MemberReservationDO;
import co.yixiang.yshop.module.store.service.reservation.MemberReservationService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController @RequestMapping("/member/reservation") public class AppMemberReservationController {
    @Resource private MemberReservationService service;
    @PostMapping("/create") @PreAuthenticated public CommonResult<Long> create(@Valid @RequestBody ReservationCreateReqVO req) { return success(service.create(getLoginUserId(), req)); }
    @GetMapping("/page") @PreAuthenticated public CommonResult<PageResult<MemberReservationDO>> page(@RequestParam(defaultValue = "1") Integer pageNo, @RequestParam(defaultValue = "10") Integer pageSize, @RequestParam(required = false) Integer status) { return success(service.page(pageNo, pageSize, getLoginUserId(), status)); }
}

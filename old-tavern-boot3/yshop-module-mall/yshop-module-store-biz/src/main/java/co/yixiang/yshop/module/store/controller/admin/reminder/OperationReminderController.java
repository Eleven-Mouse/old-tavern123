package co.yixiang.yshop.module.store.controller.admin.reminder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.store.dal.dataobject.reminder.OperationReminderDO;
import co.yixiang.yshop.module.store.service.reminder.OperationReminderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/store/operation-reminder")
@RequiredArgsConstructor
public class OperationReminderController {
    private final OperationReminderService service;

    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('order:dine-order:query')")
    public CommonResult<PageResult<OperationReminderDO>> page(@Valid OperationReminderPageReqVO req) { return success(service.page(req)); }

    @GetMapping("/unread-count")
    @PreAuthorize("@ss.hasPermission('order:dine-order:query')")
    public CommonResult<Long> unreadCount() { return success(service.unreadCount()); }

    @PostMapping("/{id}/read")
    @PreAuthorize("@ss.hasPermission('order:dine-order:operate')")
    public CommonResult<Boolean> read(@PathVariable Long id) { service.read(id); return success(true); }

    @PostMapping("/{id}/handle")
    @PreAuthorize("@ss.hasPermission('order:dine-order:operate')")
    public CommonResult<Boolean> handle(@PathVariable Long id, @Valid @RequestBody OperationReminderHandleReqVO req) {
        service.handle(id, req); return success(true);
    }
}

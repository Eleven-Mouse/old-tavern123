package co.yixiang.yshop.module.member.controller.admin.bottle;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.member.service.bottle.BottlePhotosService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController @RequestMapping("/member/bottle-photos") @Validated
@PreAuthorize("@ss.hasPermission('member:bottle-storage:manage') && @ss.hasAnyRoles('super_admin', 'manager')")
public class BottlePhotosController {
    @Resource private BottlePhotosService service;
    @PostMapping("/create") public CommonResult<Long> create(@Valid @RequestBody BottlePhotosService.Create req) { return success(service.create(req, getLoginUserId())); }
    @GetMapping("/list") public CommonResult<List<BottlePhotosService.Photo>> list(@RequestParam @Positive Long memberId, @RequestParam @Positive Long storageId) { return success(service.adminPhotos(memberId, storageId)); }
}

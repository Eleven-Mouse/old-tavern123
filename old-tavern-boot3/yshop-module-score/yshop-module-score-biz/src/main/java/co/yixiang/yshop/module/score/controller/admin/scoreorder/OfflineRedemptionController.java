package co.yixiang.yshop.module.score.controller.admin.scoreorder;

import co.yixiang.yshop.framework.common.pojo.*;
import co.yixiang.yshop.module.score.dal.dataobject.offline.*;
import co.yixiang.yshop.module.score.dal.dataobject.scoreproduct.ScoreProductDO;
import co.yixiang.yshop.module.score.dal.mysql.offline.OfflineRedemptionMapper;
import co.yixiang.yshop.module.score.dal.mysql.scoreproduct.ScoreProductMapper;
import co.yixiang.yshop.module.score.service.scoreorder.OfflineRedemptionService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/score/offline")
public class OfflineRedemptionController {
    @Resource private OfflineRedemptionService service;
    @Resource private OfflineRedemptionMapper redemptions;
    @Resource private ScoreProductMapper products;
    public record Redeem(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,40}") String requestId,
                         @NotNull @Positive Long memberId, @NotNull @Positive Long productId, @Min(1) @Max(10000) int quantity,
                         @NotBlank @Size(max = 200) String reason, @AssertTrue boolean memberConfirmed) {}
    public record Action(@NotNull Long id, @NotBlank @Size(max = 200) String reason, boolean restock, @AssertTrue boolean confirmed) {}
    public record GiftSave(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,40}") String requestId, Long id,
                           @NotBlank @Size(max = 100) String title, @Min(1) @Max(100000000) int score,
                           @Min(0) @Max(1000000) int stock, Integer expectedStock, @Size(max = 255) String image,
                           @Min(0) @Max(1) int isSwitch, @NotBlank @Size(max = 200) String reason) {}
    @PostMapping("/gift/save") @PreAuthorize("@ss.hasPermission('member:point:gift')")
    public CommonResult<Long> saveGift(@Valid @RequestBody GiftSave req) { return success(service.saveGift(req, getLoginUserId())); }
    @PostMapping("/redeem") @PreAuthorize("@ss.hasPermission('member:point:redeem')")
    public CommonResult<Long> redeem(@Valid @RequestBody Redeem req) { return success(service.redeem(req.requestId(), req.memberId(), req.productId(), req.quantity(), req.reason(), getLoginUserId())); }
    @PostMapping("/deliver") @PreAuthorize("@ss.hasPermission('member:point:redeem')")
    public CommonResult<Boolean> deliver(@Valid @RequestBody Action req) { service.deliver(req.id(), getLoginUserId()); return success(true); }
    @PostMapping("/cancel") @PreAuthorize("@ss.hasPermission('member:point:revoke')")
    public CommonResult<Boolean> cancel(@Valid @RequestBody Action req) { service.cancel(req.id(), req.reason(), false, true, getLoginUserId()); return success(true); }
    @PostMapping("/return") @PreAuthorize("@ss.hasPermission('member:point:revoke')")
    public CommonResult<Boolean> returned(@Valid @RequestBody Action req) { service.cancel(req.id(), req.reason(), true, req.restock(), getLoginUserId()); return success(true); }
    @GetMapping("/page") @PreAuthorize("@ss.hasPermission('member:user:query')")
    public CommonResult<PageResult<OfflineRedemptionDO>> page(@RequestParam Long memberId, @Valid PageParam page) {
        return success(redemptions.selectPage(page, new LambdaQueryWrapper<OfflineRedemptionDO>().eq(OfflineRedemptionDO::getMemberId, memberId).orderByDesc(OfflineRedemptionDO::getId)));
    }
    @GetMapping("/gifts") @PreAuthorize("@ss.hasPermission('member:user:query')")
    public CommonResult<PageResult<ScoreProductDO>> gifts(@Valid PageParam page, @RequestParam(defaultValue = "false") boolean manage) {
        return success(products.selectPage(page, new LambdaQueryWrapper<ScoreProductDO>().eq(!manage, ScoreProductDO::getIsSwitch, 1).orderByDesc(ScoreProductDO::getId)));
    }
}

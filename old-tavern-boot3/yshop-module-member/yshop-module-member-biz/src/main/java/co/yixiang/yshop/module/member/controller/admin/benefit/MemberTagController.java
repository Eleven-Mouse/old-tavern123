package co.yixiang.yshop.module.member.controller.admin.benefit;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberTagDefinitionDO;
import co.yixiang.yshop.module.member.service.benefit.MemberTagCatalogService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/member/tag-catalog")
public class MemberTagController {
    @Resource private MemberTagCatalogService service;

    public record Save(Long id, @NotBlank @Size(max = 30) String name,
                       @NotNull Boolean customerVisible, @NotNull Boolean enabled,
                       @NotNull @Min(0) Integer version) {}
    public record Bind(@NotNull @Positive Long memberId, @NotNull @Min(0) Integer version,
                       @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,40}") String requestId,
                       @NotNull @Size(max = 20) List<@NotNull @Positive Long> tagIds,
                       @NotNull @Size(max = 20) Map<@NotNull @Positive Long, @NotNull @Min(0) Integer> tagVersions) {}

    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermission('member:tag:query')")
    public CommonResult<List<MemberTagDefinitionDO>> list() { return success(service.list()); }

    @PostMapping("/save")
    @PreAuthorize("@ss.hasPermission('member:tag:manage') && @ss.hasAnyRoles('super_admin', 'manager')")
    public CommonResult<Long> save(@Valid @RequestBody Save req) { return success(service.save(req, getLoginUserId())); }

    @GetMapping("/member")
    @PreAuthorize("@ss.hasPermission('member:tag:query')")
    public CommonResult<MemberTagCatalogService.Selection> member(@RequestParam Long memberId) { return success(service.selection(memberId)); }

    @PostMapping("/bind")
    @PreAuthorize("@ss.hasPermission('member:tag:set') && @ss.hasAnyRoles('super_admin', 'manager')")
    public CommonResult<Boolean> bind(@Valid @RequestBody Bind req) { service.bind(req, getLoginUserId()); return success(true); }
}

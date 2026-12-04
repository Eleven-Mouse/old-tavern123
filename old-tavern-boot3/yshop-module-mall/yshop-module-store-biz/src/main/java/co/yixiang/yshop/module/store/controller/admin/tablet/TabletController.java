package co.yixiang.yshop.module.store.controller.admin.tablet;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.store.service.tablet.*;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/tablet")
@RequiredArgsConstructor
@Validated
public class TabletController {
    private final TabletDeviceService devices;
    private final TabletSnapshotService snapshots;

    public record PairRequest(@NotBlank @Pattern(regexp = "[A-Za-z0-9-]{8,64}") String deviceCode,
                              @NotBlank @Size(max = 50) String name, @NotNull @Positive Long shopId) {}
    public record LoginRequest(@NotBlank @Pattern(regexp = "[A-Za-z0-9-]{8,64}") String deviceCode,
                               @NotBlank @Pattern(regexp = "[0-9a-f]{16}") String pairingCode) {}

    @PostMapping("/devices/pair")
    @PreAuthorize("@ss.hasPermission('store:tablet:manage')")
    public CommonResult<TabletDeviceService.Pairing> pair(@Valid @RequestBody PairRequest req) {
        return success(devices.pair(req.deviceCode(), req.name(), req.shopId()));
    }

    @GetMapping("/devices")
    @PreAuthorize("@ss.hasPermission('store:tablet:manage')")
    public CommonResult<List<TabletDeviceService.Device>> list() { return success(devices.list()); }

    @GetMapping("/devices/active")
    @PreAuthorize("@ss.hasPermission('store:tablet:manage')")
    public CommonResult<List<TabletDeviceService.Device>> activeList() { return success(devices.activeList()); }

    @PostMapping("/devices/{id}/revoke")
    @PreAuthorize("@ss.hasPermission('store:tablet:manage')")
    public CommonResult<Boolean> revoke(@PathVariable("id") Long id) { devices.revoke(id); return success(true); }

    // PermitAll 仅跳过员工登录，以下接口仍必须通过独立设备鉴权。
    @PostMapping("/login") @PermitAll
    public CommonResult<TabletDeviceService.Login> login(@Valid @RequestBody LoginRequest req) {
        return success(devices.login(req.deviceCode(), req.pairingCode()));
    }

    @GetMapping("/overview") @PermitAll
    public CommonResult<TabletSnapshot> overview(@RequestHeader("X-Tablet-Token") String token) {
        return success(snapshots.snapshot(token));
    }

    @GetMapping("/order-detail") @PermitAll
    public CommonResult<TabletSnapshot.Table> detail(@RequestHeader("X-Tablet-Token") String token,
                                                    @RequestParam("tableId") Long tableId) {
        return success(snapshots.detail(token, tableId));
    }
}

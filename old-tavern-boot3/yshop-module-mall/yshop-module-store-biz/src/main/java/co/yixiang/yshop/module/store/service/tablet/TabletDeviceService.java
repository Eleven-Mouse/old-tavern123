package co.yixiang.yshop.module.store.service.tablet;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.store.dal.dataobject.tablet.TabletDeviceDO;
import co.yixiang.yshop.module.store.dal.mysql.tablet.TabletDeviceMapper;
import co.yixiang.yshop.module.store.dal.mysql.tablet.TabletReadMapper;
import co.yixiang.yshop.module.system.api.permission.PermissionApi;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TabletDeviceService {
    public static final String PERMISSION = "store:tablet:manage";
    private final TabletDeviceMapper devices;
    private final TabletReadMapper read;
    private final PermissionApi permissions;
    private final AdminUserApi users;
    private static final SecureRandom RANDOM = new SecureRandom();

    public record Pairing(String pairingCode, LocalDateTime expires) {}
    public record Login(String token, Long shopId, LocalDateTime expires) {}
    public record Device(Long id, String deviceCode, String name, Long shopId, boolean revoked, LocalDateTime expires) {}

    @Transactional(rollbackFor = Exception.class)
    public Pairing pair(String code, String name, Long shopId) {
        checkShop(shopId);
        if (read.shopExists(shopId) == null) throw new ServiceException(400, "门店不存在");
        TabletDeviceDO device = devices.selectOne(TabletDeviceDO::getDeviceCode, code);
        if (device != null) checkShop(device.getShopId());
        if (device == null) {
            device = new TabletDeviceDO();
            device.setDeviceCode(code); device.setName(name); device.setShopId(shopId);
            device.setOwnerId(SecurityFrameworkUtils.getLoginUserId()); device.setRevoked(true);
            devices.insert(device);
        }
        String pairing = random(8);
        LocalDateTime expires = LocalDateTime.now().plusMinutes(10);
        devices.update(null, new LambdaUpdateWrapper<TabletDeviceDO>().eq(TabletDeviceDO::getId, device.getId())
                .set(TabletDeviceDO::getName, name).set(TabletDeviceDO::getShopId, shopId)
                .set(TabletDeviceDO::getOwnerId, SecurityFrameworkUtils.getLoginUserId())
                .set(TabletDeviceDO::getPairingHash, hash(pairing)).set(TabletDeviceDO::getPairingExpires, expires)
                .set(TabletDeviceDO::getTokenHash, null).set(TabletDeviceDO::getTokenExpires, null)
                .set(TabletDeviceDO::getRevoked, true));
        return new Pairing(pairing, expires);
    }

    @Transactional(rollbackFor = Exception.class)
    public Login login(String code, String pairing) {
        TabletDeviceDO device = devices.selectOne(TabletDeviceDO::getDeviceCode, code);
        LocalDateTime now = LocalDateTime.now();
        String digest = hash(pairing);
        if (device == null || !digest.equals(device.getPairingHash())
                || device.getPairingExpires() == null || !device.getPairingExpires().isAfter(now)) throw unauthorized();
        checkOwner(device);
        String token = random(32);
        LocalDateTime expires = now.plusDays(90);
        int changed = devices.update(null, new LambdaUpdateWrapper<TabletDeviceDO>()
                .eq(TabletDeviceDO::getId, device.getId()).eq(TabletDeviceDO::getPairingHash, digest)
                .gt(TabletDeviceDO::getPairingExpires, now)
                .set(TabletDeviceDO::getPairingHash, null).set(TabletDeviceDO::getPairingExpires, null)
                .set(TabletDeviceDO::getTokenHash, hash(token)).set(TabletDeviceDO::getTokenExpires, expires)
                .set(TabletDeviceDO::getRevoked, false));
        if (changed != 1) throw unauthorized();
        return new Login(token, device.getShopId(), expires);
    }

    public TabletDeviceDO authenticate(String token) {
        if (token == null || !token.matches("[0-9a-f]{64}")) throw unauthorized();
        TabletDeviceDO device = devices.selectOne(TabletDeviceDO::getTokenHash, hash(token));
        if (device == null || !Boolean.FALSE.equals(device.getRevoked()) || device.getTokenExpires() == null
                || !device.getTokenExpires().isAfter(LocalDateTime.now())) throw unauthorized();
        checkOwner(device);
        return device;
    }

    private void checkOwner(TabletDeviceDO device) {
        var owner = users.getUser(device.getOwnerId());
        if (owner == null || !Integer.valueOf(0).equals(owner.getStatus())
                || !permissions.hasAnyPermissions(device.getOwnerId(), PERMISSION)) throw unauthorized();
    }

    public List<Device> list() {
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        return devices.selectList(new LambdaQueryWrapper<TabletDeviceDO>()
                .eq(shopId != null && shopId > 0, TabletDeviceDO::getShopId, shopId)
                .orderByDesc(TabletDeviceDO::getId)).stream()
                .map(d -> new Device(d.getId(), d.getDeviceCode(), d.getName(), d.getShopId(),
                        Boolean.TRUE.equals(d.getRevoked()), d.getTokenExpires())).toList();
    }

    public List<Device> activeList() {
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        return devices.selectList(new LambdaQueryWrapper<TabletDeviceDO>()
                .eq(shopId != null && shopId > 0, TabletDeviceDO::getShopId, shopId)
                .and(q -> q.isNotNull(TabletDeviceDO::getTokenHash).or().isNotNull(TabletDeviceDO::getPairingHash))
                .orderByDesc(TabletDeviceDO::getId)).stream()
                .map(d -> new Device(d.getId(), d.getDeviceCode(), d.getName(), d.getShopId(),
                        Boolean.TRUE.equals(d.getRevoked()), d.getTokenExpires())).toList();
    }

    public void revoke(Long id) {
        TabletDeviceDO device = devices.selectById(id);
        if (device == null) throw new ServiceException(404, "设备不存在");
        checkShop(device.getShopId());
        devices.update(null, new LambdaUpdateWrapper<TabletDeviceDO>().eq(TabletDeviceDO::getId, id)
                .set(TabletDeviceDO::getRevoked, true).set(TabletDeviceDO::getTokenHash, null)
                .set(TabletDeviceDO::getPairingHash, null));
    }

    private void checkShop(Long shopId) {
        Long allowed = SecurityFrameworkUtils.getLoginUser().getShopId();
        if (allowed != null && allowed > 0 && !allowed.equals(shopId)) throw new ServiceException(403, "不能管理其他门店的设备");
    }

    public static ServiceException unauthorized() { return new ServiceException(401, "设备凭证无效或已撤销，请重新配对"); }

    static String random(int length) {
        byte[] bytes = new byte[length]; RANDOM.nextBytes(bytes); return HexFormat.of().formatHex(bytes);
    }

    public static String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}

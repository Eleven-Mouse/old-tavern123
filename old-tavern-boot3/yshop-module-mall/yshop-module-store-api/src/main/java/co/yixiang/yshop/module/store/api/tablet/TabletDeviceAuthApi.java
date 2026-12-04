package co.yixiang.yshop.module.store.api.tablet;

/** 校验设备凭据并返回绑定的店铺标识。 */
public interface TabletDeviceAuthApi {
    Long authenticate(String token);
}

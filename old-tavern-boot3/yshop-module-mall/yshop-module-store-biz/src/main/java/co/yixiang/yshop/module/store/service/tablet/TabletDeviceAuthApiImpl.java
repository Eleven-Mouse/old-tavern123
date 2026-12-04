package co.yixiang.yshop.module.store.service.tablet;

import co.yixiang.yshop.module.store.api.tablet.TabletDeviceAuthApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TabletDeviceAuthApiImpl implements TabletDeviceAuthApi {
    private final TabletDeviceService devices;

    @Override
    public Long authenticate(String token) {
        return devices.authenticate(token).getShopId();
    }
}

package co.yixiang.yshop.module.store.service.tablet;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.store.dal.mysql.tablet.TabletReadMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TabletStoreScope {
    private final TabletReadMapper read;

    public Long tableShopId() {
        var ids = read.tableShopIds();
        if (ids.size() != 1 || ids.get(0) == null || ids.get(0) <= 0) {
            throw new ServiceException(409, "桌台数据尚未就绪或存在不一致，请联系管理员核对");
        }
        return ids.get(0);
    }
}

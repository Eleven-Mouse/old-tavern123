package co.yixiang.yshop.module.store.service.tablet;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.api.dineorder.TableBillApi;
import co.yixiang.yshop.module.store.dal.mysql.table.TableMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TabletTableBillService {
    private final TabletDeviceService devices;
    private final TableMapper tables;
    private final TableBillApi bills;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TableBillApi.Bill read(String token, Long tableId) {
        var device = devices.authenticate(token);
        var table = tables.selectById(tableId);
        if (table == null || !device.getShopId().equals(table.getShopId())) {
            throw new ServiceException(404, "桌台不存在或不属于本设备门店");
        }
        return bills.getCurrentBill(tableId);
    }
}

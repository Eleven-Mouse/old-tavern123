package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.store.api.table.TableBillContextApi;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TableItemThumbnailServiceTest {
    @Test
    void onlyReturnsValidTableSessionItemAndNeverBuildsWholeBill() {
        var tables = mock(TableBillContextApi.class);
        var items = mock(StoreOrderCartInfoMapper.class);
        var orders = mock(StoreOrderMapper.class);
        var images = mock(ProductThumbnailApi.class);
        var service = new TableItemThumbnailService(tables, items, orders, images);
        when(tables.billContextByToken(1L, "valid")).thenReturn(new TableBillContextApi.Context(1L, 2L, "A", 3L));
        when(items.selectById(9L)).thenReturn(StoreOrderCartInfoDO.builder().oid(5L).image("snapshot").number(1).build());
        StoreOrderDO order = new StoreOrderDO().setTableId(1L).setShopId(2L).setTableSessionId(3L).setDineType(1).setOrderState(20);
        when(orders.selectById(5L)).thenReturn(order);
        when(images.get("snapshot")).thenReturn(new byte[]{1});
        assertNull(service.get(1L, 9L, "invalid"));
        order.setTableSessionId(4L);
        assertNull(service.get(1L, 9L, "valid"));
        order.setTableSessionId(3L).setShopId(6L);
        assertNull(service.get(1L, 9L, "valid"));
        order.setShopId(2L).setOrderState(-10);
        assertNull(service.get(1L, 9L, "valid"));
        order.setOrderState(20);
        assertArrayEquals(new byte[]{1}, service.get(1L, 9L, "valid"));
        verify(images, times(1)).get("snapshot");
    }
}

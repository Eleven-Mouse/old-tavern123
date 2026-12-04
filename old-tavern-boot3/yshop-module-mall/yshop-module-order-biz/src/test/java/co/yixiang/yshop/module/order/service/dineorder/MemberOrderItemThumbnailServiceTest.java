package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MemberOrderItemThumbnailServiceTest {
    @Test
    void onlyOwnerCanReadOrderSnapshotImage() {
        var items = mock(StoreOrderCartInfoMapper.class);
        var orders = mock(StoreOrderMapper.class);
        var images = mock(ProductThumbnailApi.class);
        var service = new MemberOrderItemThumbnailService(items, orders, images);
        when(items.selectById(8L)).thenReturn(StoreOrderCartInfoDO.builder().oid(2L).image("image").build());
        when(orders.selectById(2L)).thenReturn(new StoreOrderDO().setUid(7L));
        when(images.get("image")).thenReturn(new byte[]{1});
        assertNull(service.get(8L, 9L));
        assertArrayEquals(new byte[]{1}, service.get(8L, 7L));
        assertNull(service.get(8L, null));
        verify(images, times(1)).get("image");
    }
}

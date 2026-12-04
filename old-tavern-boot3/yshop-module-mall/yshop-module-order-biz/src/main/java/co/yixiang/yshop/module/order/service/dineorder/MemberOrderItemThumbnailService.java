package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import org.springframework.stereotype.Service;

@Service
public class MemberOrderItemThumbnailService {
    private final StoreOrderCartInfoMapper items;
    private final StoreOrderMapper orders;
    private final ProductThumbnailApi images;
    public MemberOrderItemThumbnailService(StoreOrderCartInfoMapper items, StoreOrderMapper orders, ProductThumbnailApi images) {
        this.items = items; this.orders = orders; this.images = images;
    }
    public byte[] get(Long itemId, Long memberId) {
        if (itemId == null || memberId == null) return null;
        StoreOrderCartInfoDO item = items.selectById(itemId);
        if (item == null || item.getOid() == null || item.getImage() == null) return null;
        StoreOrderDO order = orders.selectById(item.getOid());
        if (order == null || !memberId.equals(order.getUid())) return null;
        return images.get(item.getImage());
    }
}

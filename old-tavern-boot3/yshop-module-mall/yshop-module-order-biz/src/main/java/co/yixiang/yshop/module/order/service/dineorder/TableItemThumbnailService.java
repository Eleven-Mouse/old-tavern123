package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.store.api.table.TableBillContextApi;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class TableItemThumbnailService {
    private final TableBillContextApi tables;
    private final StoreOrderCartInfoMapper items;
    private final StoreOrderMapper orders;
    private final ProductThumbnailApi images;
    public TableItemThumbnailService(TableBillContextApi tables, StoreOrderCartInfoMapper items,
                                     StoreOrderMapper orders, ProductThumbnailApi images) {
        this.tables = tables; this.items = items; this.orders = orders; this.images = images;
    }
    public byte[] get(Long tableId, Long itemId, String token) {
        if (tableId == null || itemId == null || token == null || token.isBlank()) return null;
        var context = tables.billContextByToken(tableId, token);
        if (context == null || context.sessionId() == null || context.shopId() == null || !tableId.equals(context.tableId())) return null;
        StoreOrderCartInfoDO item = items.selectById(itemId);
        if (item == null || item.getOid() == null || item.getImage() == null
                || item.getNumber() == null || item.getNumber() <= 0) return null;
        StoreOrderDO order = orders.selectById(item.getOid());
        if (order == null || !tableId.equals(order.getTableId()) || !context.shopId().equals(order.getShopId())
                || !context.sessionId().equals(order.getTableSessionId()) || !Integer.valueOf(1).equals(order.getDineType()) || order.getOrderState() == null
                || !List.of(10, 20, 30, 40, 50, 60, 70).contains(order.getOrderState())) return null;
        return images.get(item.getImage());
    }
}

package co.yixiang.yshop.module.order.api.table;

import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

/**
 * 订单桌台信息 API 实现类
 *
 * @author yshop
 */
@Service
@Validated
public class StoreOrderTableApiImpl implements StoreOrderTableApi {

    @Resource
    private StoreOrderMapper storeOrderMapper;
    @Resource private co.yixiang.yshop.module.order.service.dineorder.KitchenPrintTaskService kitchenPrintTasks;

    @Override
    public void updateTableInfo(Long orderId, Long tableId, String tableCode) {
        StoreOrderDO update = new StoreOrderDO();
        update.setId(orderId);
        update.setTableId(tableId);
        update.setTableCode(tableCode);
        storeOrderMapper.updateById(update);
        if (kitchenPrintTasks != null) kitchenPrintTasks.invalidateOrder(orderId);
    }

}

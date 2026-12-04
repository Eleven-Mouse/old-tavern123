package co.yixiang.yshop.module.order.api.table;

import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TableOrderStateApiImpl implements TableOrderStateApi {
    private final StoreOrderMapper mapper;

    @Override
    public List<OrderState> activeOrders(Long tableId) {
        return mapper.selectList(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getTableId, tableId).eq(StoreOrderDO::getDineType, 1)
                .between(StoreOrderDO::getOrderState, 10, 60).orderByAsc(StoreOrderDO::getId))
                .stream().map(o -> new OrderState(o.getId(), o.getOrderState())).toList();
    }

    @Override
    public void bindSession(Long tableId, Long sessionId) {
        mapper.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getTableId, tableId).eq(StoreOrderDO::getDineType, 1)
                .between(StoreOrderDO::getOrderState, 10, 60).set(StoreOrderDO::getTableSessionId, sessionId));
    }
}

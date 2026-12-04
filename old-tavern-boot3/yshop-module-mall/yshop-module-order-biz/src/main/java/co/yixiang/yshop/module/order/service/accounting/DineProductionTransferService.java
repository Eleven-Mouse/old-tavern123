package co.yixiang.yshop.module.order.service.accounting;

import co.yixiang.yshop.module.order.dal.dataobject.accounting.*;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineProductionDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.accounting.*;
import co.yixiang.yshop.module.order.dal.mysql.production.DineProductionMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.service.production.ProductionCounts;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Objects;

/** 分桌按待制作、制作中、已出品的顺序迁移数量，工资事实不复制。 */
@Service
@RequiredArgsConstructor
public class DineProductionTransferService {
    private final DineProductionMapper production;
    private final StoreOrderCartInfoMapper items;
    private final DineItemSnapshotMapper snapshots;
    private final DineProductionEventMapper events;

    public void split(StoreOrderDO order, StoreOrderCartInfoDO source, StoreOrderCartInfoDO target) {
        split(order, source, target, 0);
    }

    public void split(StoreOrderDO order, StoreOrderCartInfoDO source, StoreOrderCartInfoDO target, int servedQuantity) {
        var current = production.selectOne(DineProductionDO::getItemId, source.getId());
        var count = counts(order, source, current);
        int currentServed = current == null || current.getServed() == null ? 0 : current.getServed();
        if (servedQuantity < 0 || servedQuantity > target.getNumber() || servedQuantity > currentServed) {
            throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "分桌上桌数量与当前进度不一致");
        }
        int remaining = target.getNumber() - servedQuantity;
        int pending = Math.min(remaining, count.pending());
        int making = Math.min(remaining - pending, count.making());
        int readyUnserved = remaining - pending - making;
        if (readyUnserved > count.ready() - currentServed) {
            throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "分桌制作进度已变化，请刷新后重试");
        }
        int ready = readyUnserved + servedQuantity;
        if (current == null) {
            current = row(source, count.making(), count.ready());
            production.insert(current);
        }
        current.setMaking(count.making() - making);
        current.setReady(count.ready() - ready);
        current.setServed(currentServed - servedQuantity);
        production.updateById(current);
        var targetProgress = row(target, making, ready);
        targetProgress.setServed(servedQuantity);
        production.insert(targetProgress);

        var snapshot = snapshots.selectById(source.getId());
        int inherited = snapshot == null || snapshot.getInheritedOutput() == null ? 0 : snapshot.getInheritedOutput();
        int recorded = events.selectList(new LambdaQueryWrapper<DineProductionEventDO>()
                .eq(DineProductionEventDO::getItemId, source.getId())
                .eq(DineProductionEventDO::getProductId, source.getProductId()))
                .stream().filter(event -> Objects.equals(event.getSpec(), source.getSpec()))
                .mapToInt(DineProductionEventDO::getQuantity).sum();
        // 历史已出品缺少完整事件时，不虚构被迁移部分的已记薪归属。
        int movedCredit = recorded + inherited >= count.ready() ? ready : 0;
        snapshots.update(null, new LambdaUpdateWrapper<DineItemSnapshotDO>().eq(DineItemSnapshotDO::getItemId, target.getId())
                .set(DineItemSnapshotDO::getInheritedOutput, movedCredit));
        if (snapshot != null) {
            snapshots.update(null, new LambdaUpdateWrapper<DineItemSnapshotDO>().eq(DineItemSnapshotDO::getItemId, source.getId())
                    .set(DineItemSnapshotDO::getInheritedOutput, Math.max(0, inherited - ready)));
        }
    }

    public boolean allReady(StoreOrderDO order) {
        var active = items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>()
                .eq(StoreOrderCartInfoDO::getOid, order.getId()).gt(StoreOrderCartInfoDO::getNumber, 0));
        return !active.isEmpty() && active.stream().allMatch(item -> counts(order, item,
                production.selectOne(DineProductionDO::getItemId, item.getId())).ready() == item.getNumber());
    }

    private ProductionCounts counts(StoreOrderDO order, StoreOrderCartInfoDO item, DineProductionDO current) {
        if (order.getOrderState() >= 40) return ProductionCounts.of(item.getNumber(), 0, item.getNumber());
        if (current != null) return ProductionCounts.of(item.getNumber(), current.getMaking() == null ? 0 : current.getMaking(),
                current.getReady() == null ? 0 : current.getReady());
        return ProductionCounts.of(item.getNumber(), order.getOrderState() == 30 ? item.getNumber() : 0, 0);
    }

    private DineProductionDO row(StoreOrderCartInfoDO item, int making, int ready) {
        var row = new DineProductionDO();
        row.setOrderId(item.getOid()); row.setItemId(item.getId()); row.setProductId(item.getProductId());
        row.setSpec(Objects.toString(item.getSpec(), "")); row.setMaking(making); row.setReady(ready); row.setServed(0);
        return row;
    }
}

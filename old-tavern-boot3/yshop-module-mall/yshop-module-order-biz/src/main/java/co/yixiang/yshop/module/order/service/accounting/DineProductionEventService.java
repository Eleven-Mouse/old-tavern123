package co.yixiang.yshop.module.order.service.accounting;

import cn.hutool.crypto.digest.DigestUtil;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.DineProductionEventDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.accounting.*;
import co.yixiang.yshop.module.order.dal.mysql.production.DineProductionMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.store.api.setting.StoreBusinessDayApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;

/** 只记录本次真实完成量，退款、换酒和分桌不删除既有劳动事实。 */
@Service
@RequiredArgsConstructor
public class DineProductionEventService {
    private final DineProductionEventMapper events;
    private final DineItemSnapshotMapper snapshots;
    private final StoreOrderCartInfoMapper items;
    private final DineProductionMapper production;
    private final StoreBusinessDayApi businessDays;

    public void recordReady(StoreOrderDO order,StoreOrderCartInfoDO item,Long maker,int quantity,String requestId) {
        record(order,item,maker,quantity,"ITEM:"+requestId);
    }

    public void recordBulkReady(StoreOrderDO order,Long maker,String requestId) {
        for(var item:items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>().eq(StoreOrderCartInfoDO::getOid,order.getId()).gt(StoreOrderCartInfoDO::getNumber,0))) {
            var current=production.selectOne(co.yixiang.yshop.module.order.dal.dataobject.production.DineProductionDO::getItemId,item.getId());
            int ready=current==null?(item.getMakerId()==null?0:item.getNumber()):Math.min(item.getNumber(),Math.max(0,current.getReady()));
            int remaining=item.getNumber()-ready;
            if(remaining>0) record(order,item,maker,remaining,"BULK:"+requestId);
        }
    }

    private void record(StoreOrderDO order,StoreOrderCartInfoDO item,Long maker,int quantity,String requestId) {
        if(quantity<=0) throw new IllegalArgumentException("出品数量必须大于零");
        String key=DigestUtil.sha256Hex(requestId);
        var existing=events.selectOne(new LambdaQueryWrapper<DineProductionEventDO>().eq(DineProductionEventDO::getOrderId,order.getId())
                .eq(DineProductionEventDO::getItemId,item.getId()).eq(DineProductionEventDO::getRequestKey,key));
        if(existing!=null) {
            if(!maker.equals(existing.getMakerId())||quantity!=existing.getQuantity()) throw new IllegalStateException("出品请求已用于其他数量或员工");
            return;
        }
        var now=LocalDateTime.now();var rule=businessDays.getRule(order.getShopId());var snapshot=snapshots.selectById(item.getId());
        var row=new DineProductionEventDO();row.setShopId(order.getShopId());row.setOrderId(order.getId());row.setItemId(item.getId());
        row.setProductId(item.getProductId());row.setSpec(item.getSpec());row.setMakerId(maker);row.setQuantity(quantity);
        row.setUnitName(snapshot==null?null:snapshot.getUnitName());row.setCompletedTime(now);row.setBusinessDate(rule.dateOf(now));
        row.setDayStart(rule.startTime());row.setRequestKey(key);events.insert(row);
    }
}

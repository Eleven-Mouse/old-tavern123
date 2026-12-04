package co.yixiang.yshop.module.order.service.accounting;

import co.yixiang.yshop.module.order.dal.dataobject.accounting.DineItemSnapshotDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.accounting.DineItemSnapshotMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.product.api.accounting.ProductAccountingApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DineItemSnapshotService {
    private final DineItemSnapshotMapper snapshots;
    private final StoreOrderCartInfoMapper items;
    private final ProductAccountingApi products;

    public void captureOrder(Long orderId) {
        for(var item:items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>().eq(StoreOrderCartInfoDO::getOid,orderId))) capture(item);
    }

    public void capture(StoreOrderCartInfoDO item) {
        if(snapshots.selectById(item.getId())!=null) return;
        snapshots.insert(fromCatalog(item));
    }

    public void exchange(StoreOrderCartInfoDO item) {
        var next=fromCatalog(item);
        if(snapshots.selectById(item.getId())==null) snapshots.insert(next);
        else snapshots.update(null,new LambdaUpdateWrapper<DineItemSnapshotDO>().eq(DineItemSnapshotDO::getItemId,item.getId())
                .set(DineItemSnapshotDO::getProductId,next.getProductId()).set(DineItemSnapshotDO::getSpec,next.getSpec())
                .set(DineItemSnapshotDO::getUnitCost,next.getUnitCost()).set(DineItemSnapshotDO::getCategoryId,next.getCategoryId())
                .set(DineItemSnapshotDO::getUnitName,next.getUnitName()).set(DineItemSnapshotDO::getInheritedOutput,0));
    }

    public void copy(Long sourceItem,Long targetItem) {
        var source=snapshots.selectById(sourceItem);
        if(source==null) return; // 历史缺失不能用当前商品成本补成历史事实。
        var copy=new DineItemSnapshotDO();copy.setItemId(targetItem);copy.setProductId(source.getProductId());copy.setSpec(source.getSpec());
        copy.setUnitCost(source.getUnitCost());copy.setCategoryId(source.getCategoryId());copy.setUnitName(source.getUnitName());snapshots.insert(copy);
    }

    private DineItemSnapshotDO fromCatalog(StoreOrderCartInfoDO item) {
        var data=products.getSnapshot(item.getProductId(),item.getSpec()==null?"":item.getSpec().replace('|',','));
        var row=new DineItemSnapshotDO();row.setItemId(item.getId());row.setProductId(item.getProductId());row.setSpec(item.getSpec());
        if(data!=null){row.setUnitCost(data.unitCost()!=null&&data.unitCost().signum()>=0?data.unitCost():null);row.setCategoryId(data.categoryId());row.setUnitName(data.unitName()==null?null:data.unitName().trim());}
        return row;
    }
}

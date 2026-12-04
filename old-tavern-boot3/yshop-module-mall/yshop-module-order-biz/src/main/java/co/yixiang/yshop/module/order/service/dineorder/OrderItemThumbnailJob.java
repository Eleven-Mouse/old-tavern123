package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
@Slf4j
@ConditionalOnProperty(name = "yshop.order.item-thumbnail.enabled", havingValue = "true")
public class OrderItemThumbnailJob {
    private final StoreOrderCartInfoMapper items;
    private final ProductThumbnailApi thumbnails;
    private long cursor;
    public OrderItemThumbnailJob(StoreOrderCartInfoMapper items, ProductThumbnailApi thumbnails) {
        this.items = items;
        this.thumbnails = thumbnails;
    }
    @Scheduled(initialDelay = 60000, fixedDelay = 60000)
    public synchronized void prepareBatch() {
        List<StoreOrderCartInfoDO> batch = items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>()
                .gt(StoreOrderCartInfoDO::getId, cursor).orderByAsc(StoreOrderCartInfoDO::getId).last("LIMIT 1"));
        if (batch.isEmpty()) { cursor = 0; return; }
        StoreOrderCartInfoDO item = batch.get(0);
        cursor = item.getId();
        try {
            if (item.getImage() != null && !item.getImage().isBlank() && !thumbnails.prepare(item.getImage()))
                log.info("订单明细缩略图未生成，明细编号：{}", cursor);
        } catch (Exception e) { log.warn("订单明细缩略图生成失败，明细编号：{}", cursor, e); }
    }
}

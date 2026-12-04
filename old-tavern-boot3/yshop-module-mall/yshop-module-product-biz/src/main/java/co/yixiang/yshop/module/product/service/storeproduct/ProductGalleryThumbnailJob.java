package co.yixiang.yshop.module.product.service.storeproduct;

import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.dal.mysql.storeproduct.StoreProductMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
@Slf4j
@ConditionalOnProperty(name = "yshop.product.gallery-thumbnail.enabled", havingValue = "true")
public class ProductGalleryThumbnailJob {
    private final StoreProductMapper products;
    private final ProductGalleryThumbnailService thumbnails;
    private long cursor;
    public ProductGalleryThumbnailJob(StoreProductMapper products, ProductGalleryThumbnailService thumbnails) {
        this.products = products;
        this.thumbnails = thumbnails;
    }
    @Scheduled(initialDelay = 30000, fixedDelay = 60000)
    public synchronized void prepareBatch() {
        List<StoreProductDO> batch = products.selectList(new LambdaQueryWrapper<StoreProductDO>()
                .eq(StoreProductDO::getIsShow, 1).gt(StoreProductDO::getId, cursor)
                .orderByAsc(StoreProductDO::getId).last("LIMIT 1"));
        if (batch.isEmpty()) { cursor = 0; return; }
        StoreProductDO product = batch.get(0);
        cursor = product.getId();
        try {
            if (!thumbnails.prepare(cursor)) log.info("商品轮播缩略图未生成，商品编号：{}", cursor);
        } catch (Exception e) {
            log.warn("商品轮播缩略图生成失败，商品编号：{}", cursor, e);
        }
    }
}

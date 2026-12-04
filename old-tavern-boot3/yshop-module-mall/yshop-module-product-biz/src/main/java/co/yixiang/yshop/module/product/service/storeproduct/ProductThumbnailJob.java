package co.yixiang.yshop.module.product.service.storeproduct;

import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.dal.mysql.storeproduct.StoreProductMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@Slf4j
@ConditionalOnProperty(name = "yshop.product.thumbnail.enabled", havingValue = "true")
public class ProductThumbnailJob {
    private final StoreProductMapper products;
    private final ProductThumbnailService thumbnails;
    private final Cache<String, Boolean> processed = CacheBuilder.newBuilder().maximumSize(10000)
            .expireAfterWrite(1, TimeUnit.HOURS).build();
    private long cursor;

    public ProductThumbnailJob(StoreProductMapper products, ProductThumbnailService thumbnails) {
        this.products = products;
        this.thumbnails = thumbnails;
    }

    @Scheduled(initialDelay = 30000, fixedDelay = 60000)
    public synchronized void prepareBatch() {
        List<StoreProductDO> batch = products.selectList(new LambdaQueryWrapper<StoreProductDO>()
                .eq(StoreProductDO::getIsShow, 1).gt(StoreProductDO::getId, cursor)
                .orderByAsc(StoreProductDO::getId).last("LIMIT 20"));
        if (batch.isEmpty()) {
            cursor = 0;
            return;
        }
        int success = 0, skipped = 0, failed = 0;
        for (StoreProductDO product : batch) {
            cursor = product.getId();
            String key = product.getId() + ":" + product.getImage();
            if (processed.getIfPresent(key) != null) {
                skipped++;
                continue;
            }
            try {
                if (thumbnails.prepare(product.getId())) success++;
                else skipped++;
                processed.put(key, Boolean.TRUE);
            } catch (Exception e) {
                failed++;
                log.warn("商品缩略图生成失败，商品编号：{}", product.getId(), e);
            }
        }
        log.info("商品缩略图批处理完成：成功 {}，跳过 {}，失败 {}，末尾商品编号 {}", success, skipped, failed, cursor);
    }
}

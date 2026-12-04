package co.yixiang.yshop.module.product.service.category;

import co.yixiang.yshop.module.product.dal.dataobject.category.ProductCategoryDO;
import co.yixiang.yshop.module.product.dal.mysql.category.ProductCategoryMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
@Slf4j
@ConditionalOnProperty(name = "yshop.product.category-thumbnail.enabled", havingValue = "true")
public class CategoryThumbnailJob {
    private final ProductCategoryMapper categories;
    private final CategoryThumbnailService images;
    private long cursor;
    public CategoryThumbnailJob(ProductCategoryMapper categories, CategoryThumbnailService images) {
        this.categories = categories; this.images = images;
    }
    @Scheduled(initialDelay = 75000, fixedDelay = 60000)
    public synchronized void prepareBatch() {
        List<ProductCategoryDO> batch = categories.selectList(new LambdaQueryWrapper<ProductCategoryDO>()
                .eq(ProductCategoryDO::getStatus, 0).gt(ProductCategoryDO::getId, cursor)
                .orderByAsc(ProductCategoryDO::getId).last("LIMIT 1"));
        if (batch.isEmpty()) { cursor = 0; return; }
        cursor = batch.get(0).getId();
        try { if (!images.prepare(cursor)) log.info("分类缩略图未生成，分类编号：{}", cursor); }
        catch (Exception e) { log.warn("分类缩略图生成失败，分类编号：{}", cursor, e); }
    }
}

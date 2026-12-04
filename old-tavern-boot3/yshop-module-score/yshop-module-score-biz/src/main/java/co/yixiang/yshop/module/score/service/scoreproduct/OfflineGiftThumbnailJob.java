package co.yixiang.yshop.module.score.service.scoreproduct;

import co.yixiang.yshop.module.score.dal.dataobject.scoreproduct.ScoreProductDO;
import co.yixiang.yshop.module.score.dal.mysql.scoreproduct.ScoreProductMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
@Slf4j
@ConditionalOnProperty(name = "yshop.score.gift-thumbnail.enabled", havingValue = "true")
public class OfflineGiftThumbnailJob {
    private final ScoreProductMapper products;
    private final OfflineGiftThumbnailService thumbnails;
    private long cursor;
    public OfflineGiftThumbnailJob(ScoreProductMapper products, OfflineGiftThumbnailService thumbnails) {
        this.products = products;
        this.thumbnails = thumbnails;
    }
    @Scheduled(initialDelay = 45000, fixedDelay = 60000)
    public synchronized void prepareBatch() {
        List<ScoreProductDO> batch = products.selectList(new LambdaQueryWrapper<ScoreProductDO>()
                .eq(ScoreProductDO::getIsSwitch, 1).gt(ScoreProductDO::getId, cursor)
                .orderByAsc(ScoreProductDO::getId).last("LIMIT 1"));
        if (batch.isEmpty()) { cursor = 0; return; }
        cursor = batch.get(0).getId();
        try {
            if (!thumbnails.prepare(cursor)) log.info("礼品缩略图未生成，礼品编号：{}", cursor);
        } catch (Exception e) { log.warn("礼品缩略图生成失败，礼品编号：{}", cursor, e); }
    }
}

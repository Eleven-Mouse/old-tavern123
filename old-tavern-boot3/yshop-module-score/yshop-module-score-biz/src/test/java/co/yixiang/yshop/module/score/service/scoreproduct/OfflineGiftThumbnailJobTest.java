package co.yixiang.yshop.module.score.service.scoreproduct;

import co.yixiang.yshop.module.score.dal.mysql.scoreproduct.ScoreProductMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OfflineGiftThumbnailJobTest {
    @Test
    void jobRequiresExplicitEnablement() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(OfflineGiftThumbnailJob.class)
                .withBean(ScoreProductMapper.class, () -> mock(ScoreProductMapper.class))
                .withBean(OfflineGiftThumbnailService.class, () -> mock(OfflineGiftThumbnailService.class));
        runner.run(context -> assertFalse(context.containsBean("offlineGiftThumbnailJob")));
        runner.withPropertyValues("yshop.score.gift-thumbnail.enabled=true")
                .run(context -> assertTrue(context.containsBean("offlineGiftThumbnailJob")));
    }
}

package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrderItemThumbnailJobTest {
    @Test
    void jobRequiresExplicitEnablement() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(OrderItemThumbnailJob.class)
                .withBean(StoreOrderCartInfoMapper.class, () -> mock(StoreOrderCartInfoMapper.class))
                .withBean(ProductThumbnailApi.class, () -> mock(ProductThumbnailApi.class));
        runner.run(context -> assertFalse(context.containsBean("orderItemThumbnailJob")));
        runner.withPropertyValues("yshop.order.item-thumbnail.enabled=true")
                .run(context -> assertTrue(context.containsBean("orderItemThumbnailJob")));
    }
}

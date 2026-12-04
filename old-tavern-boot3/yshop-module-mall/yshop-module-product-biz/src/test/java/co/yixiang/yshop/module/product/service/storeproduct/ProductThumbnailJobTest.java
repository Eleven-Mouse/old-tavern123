package co.yixiang.yshop.module.product.service.storeproduct;

import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.dal.mysql.storeproduct.StoreProductMapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class ProductThumbnailJobTest {
    @Test
    void batchJobRequiresExplicitEnablement() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(ProductThumbnailJob.class)
                .withBean(StoreProductMapper.class, () -> mock(StoreProductMapper.class))
                .withBean(ProductThumbnailService.class, () -> mock(ProductThumbnailService.class));
        runner.run(context -> assertFalse(context.containsBean("productThumbnailJob")));
        runner.withPropertyValues("yshop.product.thumbnail.enabled=true")
                .run(context -> assertTrue(context.containsBean("productThumbnailJob")));
    }

    @Test
    void skipsCompletedImagesAndRetriesFailuresOnNextScan() throws Exception {
        StoreProductMapper products = mock(StoreProductMapper.class);
        ProductThumbnailService thumbnails = mock(ProductThumbnailService.class);
        StoreProductDO first = new StoreProductDO().setId(1L).setImage("one");
        StoreProductDO second = new StoreProductDO().setId(2L).setImage("two");
        when(products.selectList(any(Wrapper.class))).thenReturn(List.of(first, second), List.of(), List.of(first, second));
        when(thumbnails.prepare(1L)).thenReturn(true);
        when(thumbnails.prepare(2L)).thenThrow(new java.io.IOException()).thenReturn(true);
        ProductThumbnailJob job = new ProductThumbnailJob(products, thumbnails);
        job.prepareBatch();
        job.prepareBatch();
        job.prepareBatch();
        verify(thumbnails, times(1)).prepare(1L);
        verify(thumbnails, times(2)).prepare(2L);
    }
}

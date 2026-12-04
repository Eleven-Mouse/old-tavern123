package co.yixiang.yshop.module.product.service.storeproduct;

import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.dal.mysql.storeproduct.StoreProductMapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProductGalleryThumbnailJobTest {
    @Test
    void jobIsDisabledUnlessExplicitlyEnabled() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(ProductGalleryThumbnailJob.class)
                .withBean(StoreProductMapper.class, () -> mock(StoreProductMapper.class))
                .withBean(ProductGalleryThumbnailService.class, () -> mock(ProductGalleryThumbnailService.class));
        runner.run(context -> assertFalse(context.containsBean("productGalleryThumbnailJob")));
        runner.withPropertyValues("yshop.product.gallery-thumbnail.enabled=true")
                .run(context -> assertTrue(context.containsBean("productGalleryThumbnailJob")));
    }
    @Test
    void retriesAfterReachingEnd() throws Exception {
        StoreProductMapper products = mock(StoreProductMapper.class);
        ProductGalleryThumbnailService thumbnails = mock(ProductGalleryThumbnailService.class);
        StoreProductDO product = new StoreProductDO().setId(1L);
        when(products.selectList(any(Wrapper.class))).thenReturn(List.of(product), List.of(), List.of(product));
        when(thumbnails.prepare(1L)).thenThrow(new java.io.IOException()).thenReturn(true);
        ProductGalleryThumbnailJob job = new ProductGalleryThumbnailJob(products, thumbnails);
        job.prepareBatch(); job.prepareBatch(); job.prepareBatch();
        verify(thumbnails, times(2)).prepare(1L);
    }
}

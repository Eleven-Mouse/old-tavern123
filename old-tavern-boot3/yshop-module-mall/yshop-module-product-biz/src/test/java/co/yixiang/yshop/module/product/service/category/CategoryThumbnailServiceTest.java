package co.yixiang.yshop.module.product.service.category;

import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.product.dal.dataobject.category.ProductCategoryDO;
import co.yixiang.yshop.module.product.dal.mysql.category.ProductCategoryMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CategoryThumbnailServiceTest {
    @Test
    void onlyServesCurrentImageOfEnabledCategory() throws Exception {
        ProductCategoryMapper categories = mock(ProductCategoryMapper.class);
        ProductThumbnailApi images = mock(ProductThumbnailApi.class);
        CategoryThumbnailService service = new CategoryThumbnailService(categories, images);
        String name = "a".repeat(64) + ".png";
        String url = "https://example.test/admin-api/infra/file/4/get/" + name;
        ProductCategoryDO category = new ProductCategoryDO().setId(1L).setPicUrl(url).setStatus(0);
        when(categories.selectById(1L)).thenReturn(category);
        when(images.prepare(url)).thenReturn(true);
        when(images.get(url)).thenReturn(new byte[]{1});
        assertTrue(service.prepare(1L));
        assertArrayEquals(new byte[]{1}, service.get(1L, name));
        assertNull(service.get(1L, "b".repeat(64) + ".png"));
        category.setStatus(1);
        assertNull(service.get(1L, name));
    }
    @Test
    void jobRequiresExplicitEnablement() {
        ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(CategoryThumbnailJob.class)
                .withBean(ProductCategoryMapper.class, () -> mock(ProductCategoryMapper.class))
                .withBean(CategoryThumbnailService.class, () -> mock(CategoryThumbnailService.class));
        runner.run(context -> assertFalse(context.containsBean("categoryThumbnailJob")));
        runner.withPropertyValues("yshop.product.category-thumbnail.enabled=true")
                .run(context -> assertTrue(context.containsBean("categoryThumbnailJob")));
    }
}

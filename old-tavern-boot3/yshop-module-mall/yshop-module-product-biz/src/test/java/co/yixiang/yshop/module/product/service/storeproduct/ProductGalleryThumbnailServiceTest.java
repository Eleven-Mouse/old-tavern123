package co.yixiang.yshop.module.product.service.storeproduct;

import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.dal.mysql.storeproduct.StoreProductMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductGalleryThumbnailServiceTest {
    @Test
    void onlyServesCurrentGalleryOfVisibleProduct() throws Exception {
        StoreProductMapper products = mock(StoreProductMapper.class);
        ProductThumbnailApi files = mock(ProductThumbnailApi.class);
        ProductGalleryThumbnailService service = new ProductGalleryThumbnailService(products, files);
        String name = "a".repeat(64) + ".jpg";
        String url = "https://example.test/admin-api/infra/file/4/get/" + name;
        StoreProductDO product = new StoreProductDO().setSliderImage(url).setIsShow(1);
        when(products.selectById(1L)).thenReturn(product);
        when(files.prepare(url)).thenReturn(true);
        when(files.get(url)).thenReturn(new byte[]{1});
        assertTrue(service.prepare(1L));
        assertArrayEquals(new byte[]{1}, service.get(1L, name));
        assertNull(service.get(1L, "b".repeat(64) + ".jpg"));
        product.setSliderImage("");
        assertNull(service.get(1L, name));
        product.setSliderImage(url).setIsShow(0);
        assertNull(service.get(1L, name));
    }
}

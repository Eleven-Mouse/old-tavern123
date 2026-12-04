package co.yixiang.yshop.module.product.service.storeproduct;

import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.dal.mysql.storeproduct.StoreProductMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductThumbnailServiceTest {
    @Test
    void onlyUsesCurrentImageOfVisibleProduct() throws Exception {
        StoreProductMapper products = mock(StoreProductMapper.class);
        ProductThumbnailApi thumbnails = mock(ProductThumbnailApi.class);
        ProductThumbnailService service = new ProductThumbnailService(products, thumbnails);
        StoreProductDO product = new StoreProductDO().setImage("current").setIsShow(1);
        when(products.selectById(1L)).thenReturn(product);
        when(thumbnails.prepare("current")).thenReturn(true);
        when(thumbnails.get("current")).thenReturn(new byte[]{1});
        assertTrue(service.prepare(1L));
        assertNull(service.get(1L, "old"));
        assertArrayEquals(new byte[]{1}, service.get(1L, "current"));
        product.setIsShow(0);
        assertFalse(service.prepare(1L));
        assertNull(service.get(1L, "current"));
        verify(thumbnails, times(1)).prepare("current");
        verify(thumbnails, times(1)).get("current");
    }

    @Test
    void cachesOnlyFoundThumbnailsAndChecksProductStateOnEveryRequest() {
        StoreProductMapper products = mock(StoreProductMapper.class);
        ProductThumbnailApi thumbnails = mock(ProductThumbnailApi.class);
        ProductThumbnailService service = new ProductThumbnailService(products, thumbnails);
        String name = "a".repeat(64) + ".jpg";
        String url = "https://example.test/admin-api/infra/file/4/get/" + name;
        StoreProductDO product = new StoreProductDO().setImage(url).setIsShow(1);
        when(products.selectById(1L)).thenReturn(product);
        when(thumbnails.get(url)).thenReturn(null, new byte[]{1});
        assertNull(service.getByName(1L, name));
        assertArrayEquals(new byte[]{1}, service.getByName(1L, name));
        assertArrayEquals(new byte[]{1}, service.getByName(1L, name));
        product.setIsShow(0);
        assertNull(service.getByName(1L, name));
        verify(thumbnails, times(2)).get(url);
    }
}

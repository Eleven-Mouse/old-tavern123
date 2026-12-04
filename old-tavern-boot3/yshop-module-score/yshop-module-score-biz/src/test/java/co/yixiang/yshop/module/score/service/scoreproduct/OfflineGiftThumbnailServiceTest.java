package co.yixiang.yshop.module.score.service.scoreproduct;

import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.score.dal.dataobject.scoreproduct.ScoreProductDO;
import co.yixiang.yshop.module.score.dal.mysql.scoreproduct.ScoreProductMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OfflineGiftThumbnailServiceTest {
    @Test
    void returnsOnlyCurrentImageForVisibleGift() throws Exception {
        ScoreProductMapper products = mock(ScoreProductMapper.class);
        ProductThumbnailApi files = mock(ProductThumbnailApi.class);
        OfflineGiftThumbnailService service = new OfflineGiftThumbnailService(products, files);
        String name = "a".repeat(64) + ".jpg";
        String url = "https://example.test/admin-api/infra/file/4/get/" + name;
        ScoreProductDO product = new ScoreProductDO().setId(1L).setImage(url).setIsSwitch(1);
        when(products.selectById(1L)).thenReturn(product);
        when(files.prepare(url)).thenReturn(true);
        when(files.get(url)).thenReturn(new byte[]{1});
        assertTrue(service.prepare(1L));
        assertArrayEquals(new byte[]{1}, service.get(1L, name));
        assertNull(service.get(1L, "b".repeat(64) + ".jpg"));
        product.setImage("");
        assertNull(service.get(1L, name));
        product.setImage(url).setIsSwitch(0);
        assertNull(service.get(1L, name));
    }
}

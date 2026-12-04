package co.yixiang.yshop.module.product.controller.app.product;

import co.yixiang.yshop.module.product.service.storeproduct.ProductThumbnailService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AppProductThumbnailControllerTest {
    @Test
    void cachesSuccessfulImagesButNotMissingImages() throws Exception {
        ProductThumbnailService service = mock(ProductThumbnailService.class);
        AppProductThumbnailController controller = new AppProductThumbnailController(service);
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(service.getByName(1L, "file.png")).thenReturn(new byte[]{1, 2});
        controller.get(1L, "file.png", response);
        assertEquals(200, response.getStatus());
        assertEquals("image/png", response.getContentType());
        assertTrue(response.getHeader("Cache-Control").contains("max-age=60"));
        assertArrayEquals(new byte[]{1, 2}, response.getContentAsByteArray());
        MockHttpServletResponse missing = new MockHttpServletResponse();
        controller.get(1L, "missing.jpg", missing);
        assertEquals(404, missing.getStatus());
        assertEquals("no-store", missing.getHeader("Cache-Control"));
    }
}

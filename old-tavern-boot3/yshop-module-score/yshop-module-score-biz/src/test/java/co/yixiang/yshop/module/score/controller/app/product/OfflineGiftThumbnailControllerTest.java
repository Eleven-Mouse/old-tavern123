package co.yixiang.yshop.module.score.controller.app.product;

import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.score.service.scoreproduct.OfflineGiftThumbnailService;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OfflineGiftThumbnailControllerTest {
    @Test
    void requiresLoginAndDoesNotCacheMissingOrPresentImages() throws Exception {
        assertNotNull(OfflineGiftThumbnailController.class.getMethod("get", Long.class, String.class,
                HttpServletResponse.class).getAnnotation(PreAuthenticated.class));
        OfflineGiftThumbnailService service = mock(OfflineGiftThumbnailService.class);
        OfflineGiftThumbnailController controller = new OfflineGiftThumbnailController(service);
        MockHttpServletResponse missing = new MockHttpServletResponse();
        controller.get(1L, "missing.jpg", missing);
        assertEquals(404, missing.getStatus());
        assertEquals("private, no-store", missing.getHeader("Cache-Control"));
        MockHttpServletResponse found = new MockHttpServletResponse();
        when(service.get(1L, "image.png")).thenReturn(new byte[]{1});
        controller.get(1L, "image.png", found);
        assertEquals(200, found.getStatus());
        assertEquals("image/png", found.getContentType());
        assertEquals("private, no-store", found.getHeader("Cache-Control"));
    }
}

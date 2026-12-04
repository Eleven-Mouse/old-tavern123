package co.yixiang.yshop.module.order.controller.app.dineorder;

import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.order.service.dineorder.TableItemThumbnailService;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AppTableItemThumbnailControllerTest {
    @Test
    void memberImageRequiresLogin() throws Exception {
        assertNotNull(AppMemberItemThumbnailController.class.getMethod("get", Long.class,
                HttpServletResponse.class).getAnnotation(PreAuthenticated.class));
    }
    @Test
    void doesNotCacheTableImagesOrMissingImages() throws Exception {
        TableItemThumbnailService images = mock(TableItemThumbnailService.class);
        AppTableItemThumbnailController controller = new AppTableItemThumbnailController(images);
        when(images.get(1L, 9L, "token")).thenReturn(new byte[]{1});
        MockHttpServletResponse found = new MockHttpServletResponse();
        controller.get(1L, 9L, "token", found);
        assertEquals(200, found.getStatus());
        assertEquals("private, no-store", found.getHeader("Cache-Control"));
        MockHttpServletResponse missing = new MockHttpServletResponse();
        controller.get(1L, 10L, "token", missing);
        assertEquals(404, missing.getStatus());
    }
}

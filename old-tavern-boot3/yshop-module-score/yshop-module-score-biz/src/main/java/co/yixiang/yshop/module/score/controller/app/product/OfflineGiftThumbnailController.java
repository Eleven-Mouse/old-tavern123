package co.yixiang.yshop.module.score.controller.app.product;

import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.score.service.scoreproduct.OfflineGiftThumbnailService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;

@RestController
@RequestMapping("/score/offline/gift-thumbnail")
public class OfflineGiftThumbnailController {
    private final OfflineGiftThumbnailService thumbnails;
    public OfflineGiftThumbnailController(OfflineGiftThumbnailService thumbnails) { this.thumbnails = thumbnails; }
    @PreAuthenticated
    @GetMapping("/{giftId}/{name}")
    public void get(@PathVariable Long giftId, @PathVariable String name, HttpServletResponse response) throws IOException {
        byte[] content = thumbnails.get(giftId, name);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
        if (content == null) { response.setStatus(HttpServletResponse.SC_NOT_FOUND); return; }
        response.setContentType(name.endsWith(".png") ? MediaType.IMAGE_PNG_VALUE : MediaType.IMAGE_JPEG_VALUE);
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }
}

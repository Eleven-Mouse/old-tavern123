package co.yixiang.yshop.module.product.controller.app.product;

import co.yixiang.yshop.module.product.service.storeproduct.ProductThumbnailService;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/product/thumbnail")
public class AppProductThumbnailController {
    private final ProductThumbnailService thumbnails;

    public AppProductThumbnailController(ProductThumbnailService thumbnails) {
        this.thumbnails = thumbnails;
    }

    @PermitAll
    @GetMapping("/{productId}/{name}")
    public void get(@PathVariable Long productId, @PathVariable String name, HttpServletResponse response) throws IOException {
        byte[] content = thumbnails.getByName(productId, name);
        if (content == null) {
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        response.setContentType(name.endsWith(".png") ? MediaType.IMAGE_PNG_VALUE : MediaType.IMAGE_JPEG_VALUE);
        response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.maxAge(1, TimeUnit.MINUTES).cachePublic().getHeaderValue());
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }
}

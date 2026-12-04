package co.yixiang.yshop.module.product.controller.app.category;

import co.yixiang.yshop.module.product.service.category.CategoryThumbnailService;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;

@RestController
@RequestMapping("/product/category-thumbnail")
public class AppCategoryThumbnailController {
    private final CategoryThumbnailService images;
    public AppCategoryThumbnailController(CategoryThumbnailService images) { this.images = images; }
    @PermitAll
    @GetMapping("/{id}/{name}")
    public void get(@PathVariable Long id, @PathVariable String name, HttpServletResponse response) throws IOException {
        byte[] content = images.get(id, name);
        if (content == null) { response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store"); response.setStatus(404); return; }
        response.setContentType(name.endsWith(".png") ? MediaType.IMAGE_PNG_VALUE : MediaType.IMAGE_JPEG_VALUE);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "public, max-age=60");
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }
}

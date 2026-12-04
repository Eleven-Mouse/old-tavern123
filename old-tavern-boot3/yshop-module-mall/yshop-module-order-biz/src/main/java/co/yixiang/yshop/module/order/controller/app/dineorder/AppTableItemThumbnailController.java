package co.yixiang.yshop.module.order.controller.app.dineorder;

import co.yixiang.yshop.module.order.service.dineorder.TableItemThumbnailService;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;

@RestController
@RequestMapping("/dine-order/table-item-thumbnail")
public class AppTableItemThumbnailController {
    private final TableItemThumbnailService images;
    public AppTableItemThumbnailController(TableItemThumbnailService images) { this.images = images; }
    @PermitAll
    @GetMapping("/{tableId}/{itemId}")
    public void get(@PathVariable Long tableId, @PathVariable Long itemId,
                    @RequestHeader("X-Table-Session") String token, HttpServletResponse response) throws IOException {
        byte[] content = images.get(tableId, itemId, token);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
        if (content == null) { response.setStatus(HttpServletResponse.SC_NOT_FOUND); return; }
        response.setContentType(content.length > 1 && content[0] == (byte) 0x89 && content[1] == 'P' ? "image/png" : "image/jpeg");
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }
}

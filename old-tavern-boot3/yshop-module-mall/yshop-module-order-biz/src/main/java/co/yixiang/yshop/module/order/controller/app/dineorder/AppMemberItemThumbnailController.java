package co.yixiang.yshop.module.order.controller.app.dineorder;

import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.order.service.dineorder.MemberOrderItemThumbnailService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/dine-order/member-item-thumbnail")
public class AppMemberItemThumbnailController {
    private final MemberOrderItemThumbnailService images;
    public AppMemberItemThumbnailController(MemberOrderItemThumbnailService images) { this.images = images; }
    @PreAuthenticated
    @GetMapping("/{itemId}")
    public void get(@PathVariable Long itemId, HttpServletResponse response) throws IOException {
        byte[] content = images.get(itemId, getLoginUserId());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
        if (content == null) { response.setStatus(HttpServletResponse.SC_NOT_FOUND); return; }
        response.setContentType(content.length > 1 && content[0] == (byte) 0x89 && content[1] == 'P' ? "image/png" : "image/jpeg");
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }
}

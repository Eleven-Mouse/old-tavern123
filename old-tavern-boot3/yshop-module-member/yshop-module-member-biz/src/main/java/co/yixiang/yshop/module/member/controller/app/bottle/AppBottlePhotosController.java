package co.yixiang.yshop.module.member.controller.app.bottle;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.member.service.bottle.BottlePhotosService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController @RequestMapping("/member/bottle-photos")
public class AppBottlePhotosController {
    @Resource private BottlePhotosService service;
    @GetMapping("/ids") @PreAuthenticated
    public CommonResult<List<Long>> ids(@RequestParam Long storageId) { return success(service.customerPhotoIds(getLoginUserId(), storageId)); }
    @GetMapping("/{storageId}/{photoId}") @PreAuthenticated
    public void photo(@PathVariable Long storageId, @PathVariable Long photoId, HttpServletResponse response) throws IOException {
        byte[] content = service.customerPhoto(getLoginUserId(), storageId, photoId);
        response.setHeader("Cache-Control", "private, no-store");
        if (content == null) { response.setStatus(404); return; }
        response.setContentType(content.length > 1 && content[0] == (byte) 0x89 && content[1] == 'P' ? "image/png" : "image/jpeg");
        response.setContentLength(content.length); response.getOutputStream().write(content);
    }
}

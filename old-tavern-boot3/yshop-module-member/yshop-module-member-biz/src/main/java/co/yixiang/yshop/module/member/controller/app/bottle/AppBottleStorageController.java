package co.yixiang.yshop.module.member.controller.app.bottle;

import co.yixiang.yshop.framework.common.pojo.*;
import co.yixiang.yshop.framework.security.core.annotations.PreAuthenticated;
import co.yixiang.yshop.module.member.service.bottle.BottleStorageService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController @RequestMapping("/member/bottle-storage")
public class AppBottleStorageController {
    @Resource private BottleStorageService service;
    @GetMapping("/my-page") @PreAuthenticated
    public CommonResult<PageResult<BottleStorageService.Item>> page(@Valid PageParam page) { return success(service.list(getLoginUserId(), page)); }

    @GetMapping("/photo/{id}") @PreAuthenticated
    public void photo(@PathVariable Long id, jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException {
        byte[] content = service.photo(getLoginUserId(), id);
        response.setHeader("Cache-Control", "private, no-store");
        if (content == null) { response.setStatus(404); return; }
        response.setContentType(content.length > 1 && content[0] == (byte) 0x89 && content[1] == 'P' ? "image/png" : "image/jpeg");
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }
}

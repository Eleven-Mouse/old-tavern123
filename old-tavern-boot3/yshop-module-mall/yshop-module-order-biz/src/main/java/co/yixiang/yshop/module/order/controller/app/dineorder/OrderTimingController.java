package co.yixiang.yshop.module.order.controller.app.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import jakarta.annotation.security.PermitAll;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

@RestController
@RequestMapping("/dine-order/timing")
public class OrderTimingController {
    @PermitAll
    @GetMapping("/clock")
    public CommonResult<Map<String, Long>> clock(jakarta.servlet.http.HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return CommonResult.success(Map.of("serverAt", System.currentTimeMillis()));
    }
}

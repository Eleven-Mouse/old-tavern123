package co.yixiang.yshop.module.store.controller.app.table;

import org.springframework.web.bind.annotation.*;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import org.springframework.validation.annotation.Validated;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;

import java.util.List;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

import co.yixiang.yshop.module.store.controller.app.table.vo.AppTableVO;
import co.yixiang.yshop.module.store.service.table.AppTableService;

@Tag(name = "用户 APP - 桌台")
@RestController
@RequestMapping("/store/table")
@Validated
public class AppTableController {

    @Resource
    private AppTableService appTableService;

    @GetMapping("/scan")
    @PermitAll
    @Operation(summary = "扫桌码解析（空台自动开台），无需登录")
    @Parameter(name = "qrToken", description = "桌码令牌", required = true)
    public CommonResult<AppTableVO> scan(@RequestParam("qrToken") String qrToken) {
        return success(appTableService.scan(qrToken));
    }

    @GetMapping("/list")
    @PermitAll
    @Operation(summary = "桌台列表及实时状态（服务员端）")
    @Parameter(name = "shopId", description = "门店id", example = "1")
    public CommonResult<List<AppTableVO>> getTableList(
            @RequestParam(value = "shopId", required = false) Long shopId) {
        return success(appTableService.getTableList(shopId));
    }

}

package co.yixiang.yshop.module.order.controller.admin.dineorder;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.excel.core.util.ExcelUtils;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.DineReceiptPageRespVO;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.DineReceiptQueryVO;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.DineReceiptRespVO;
import co.yixiang.yshop.module.order.service.dineorder.DineReceiptService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/dine-order/receipts")
@RequiredArgsConstructor
public class DineReceiptController {
    private final DineReceiptService service;

    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('order:dine-order:query')")
    public CommonResult<DineReceiptPageRespVO> page(@Valid DineReceiptQueryVO q) {
        return success(service.page(q));
    }

    @GetMapping("/export")
    @PreAuthorize("@ss.hasPermission('order:dine-order:export')")
    public void export(@Valid DineReceiptQueryVO q, HttpServletResponse response) throws IOException {
        ExcelUtils.write(response, "堂食收款记录.xlsx", "收款记录", DineReceiptRespVO.class, service.export(q));
    }
}

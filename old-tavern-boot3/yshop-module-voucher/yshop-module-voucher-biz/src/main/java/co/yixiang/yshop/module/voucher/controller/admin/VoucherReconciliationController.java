package co.yixiang.yshop.module.voucher.controller.admin;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.excel.core.util.ExcelUtils;
import co.yixiang.yshop.module.voucher.controller.vo.*;
import co.yixiang.yshop.module.voucher.service.VoucherReconciliationService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/voucher/reconciliation")
@RequiredArgsConstructor
@Validated
public class VoucherReconciliationController {
    private final VoucherReconciliationService service;

    @GetMapping("/page")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('voucher:query')")
    public CommonResult<VoucherReconciliationService.Result> page(@Valid VoucherReconciliationQueryVO query) {
        return success(service.page(query));
    }

    @GetMapping("/export")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('voucher:export')")
    public void export(@Valid VoucherReconciliationQueryVO query, HttpServletResponse response) throws IOException {
        ExcelUtils.write(response, "验券对账.xlsx", "对账流水", VoucherReconciliationExcelVO.class, service.export(query));
    }
}

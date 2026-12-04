package co.yixiang.yshop.module.voucher.controller.admin;

import co.yixiang.yshop.framework.common.pojo.*;
import co.yixiang.yshop.framework.excel.core.util.ExcelUtils;
import co.yixiang.yshop.module.voucher.controller.vo.*;
import co.yixiang.yshop.module.voucher.dal.dataobject.VoucherRedeemLogDO;
import co.yixiang.yshop.module.voucher.service.VoucherService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;
import static co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController @RequestMapping("/voucher") @Validated
public class VoucherController {
    @Resource private VoucherService voucherService;
    @GetMapping("/page") @PreAuthorize("@ss.hasPermission('voucher:query')") @Operation(summary = "核销记录分页")
    public CommonResult<PageResult<VoucherRedeemLogDO>> page(@Valid VoucherPageReqVO reqVO) { return success(voucherService.getPage(reqVO)); }
    @PostMapping("/redeem/cancel") @PreAuthorize("@ss.hasPermission('voucher:cancel')") @Operation(summary = "取消核销")
    public CommonResult<Boolean> cancel(@Valid @RequestBody VoucherCancelReqVO reqVO) { voucherService.cancel(reqVO, getLoginUserId()); return success(true); }
    @PostMapping("/import") @PreAuthorize("@ss.hasPermission('voucher:import')") @Operation(summary = "导入券码")
    public CommonResult<Integer> importExcel(@RequestParam("file") MultipartFile file) throws IOException { return success(voucherService.importExcel(ExcelUtils.read(file, VoucherImportExcelVO.class))); }
    @GetMapping("/export") @PreAuthorize("@ss.hasPermission('voucher:export')") @Operation(summary = "导出核销对账")
    public void export(@Valid VoucherPageReqVO reqVO, HttpServletResponse response) throws IOException { ExcelUtils.write(response, "验券对账.xls", "核销流水", VoucherRedeemLogDO.class, voucherService.getPage(reqVO).getList()); }
    @GetMapping("/reconcile/pending") @PreAuthorize("@ss.hasPermission('voucher:reconcile')") @Operation(summary = "待对账券")
    public CommonResult<PageResult<VoucherRedeemLogDO>> pending(@Valid VoucherPageReqVO reqVO) { return success(voucherService.getPage(reqVO)); }
    @GetMapping("/stats") @PreAuthorize("@ss.hasPermission('voucher:query')") @Operation(summary = "验券统计")
    public CommonResult<Map<String, Object>> stats() { return success(voucherService.getStats()); }
}

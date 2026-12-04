package co.yixiang.yshop.module.store.controller.admin.table;

import org.springframework.web.bind.annotation.*;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;

import jakarta.validation.Valid;
import java.util.List;
import java.io.IOException;
import jakarta.servlet.http.HttpServletResponse;

import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.common.pojo.CommonResult;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

import co.yixiang.yshop.module.store.controller.admin.table.vo.*;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;
import co.yixiang.yshop.module.store.convert.table.TableConvert;
import co.yixiang.yshop.module.store.service.table.TableQrcodeService;
import co.yixiang.yshop.module.store.service.table.TableService;

@Tag(name = "管理后台 - 桌台管理")
@RestController
@RequestMapping("/store/table")
@Validated
public class TableController {

    @Resource
    private TableService tableService;
    @Resource
    private TableQrcodeService tableQrcodeService;

    @PostMapping("/create")
    @Operation(summary = "创建桌台")
    @PreAuthorize("@ss.hasPermission('store:table:create')")
    public CommonResult<Long> createTable(@Valid @RequestBody TableCreateReqVO createReqVO) {
        return success(tableService.createTable(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新桌台")
    @PreAuthorize("@ss.hasPermission('store:table:update')")
    public CommonResult<Boolean> updateTable(@Valid @RequestBody TableUpdateReqVO updateReqVO) {
        tableService.updateTable(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除桌台（有未结订单则拒绝）")
    @Parameter(name = "id", description = "桌台id", required = true)
    @PreAuthorize("@ss.hasPermission('store:table:delete')")
    public CommonResult<Boolean> deleteTable(@RequestParam("id") Long id) {
        tableService.deleteTable(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得桌台")
    @Parameter(name = "id", description = "桌台id", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('store:table:query')")
    public CommonResult<TableRespVO> getTable(@RequestParam("id") Long id) {
        TableDO table = tableService.getTable(id);
        return success(TableConvert.INSTANCE.convert(table));
    }

    @GetMapping("/page")
    @Operation(summary = "获得桌台分页")
    @PreAuthorize("@ss.hasPermission('store:table:query')")
    public CommonResult<PageResult<TableRespVO>> getTablePage(@Valid TablePageReqVO pageVO) {
        PageResult<TableDO> pageResult = tableService.getTablePage(pageVO);
        return success(TableConvert.INSTANCE.convertPage(pageResult));
    }

    @GetMapping("/list")
    @Operation(summary = "获得桌台列表（网格视图用）")
    @Parameter(name = "shopId", description = "门店id", example = "1")
    @PreAuthorize("@ss.hasPermission('store:table:query')")
    public CommonResult<List<TableRespVO>> getTableList(@RequestParam(value = "shopId", required = false) Long shopId) {
        return success(TableConvert.INSTANCE.convertList(tableService.getTableList(shopId)));
    }

    @PostMapping("/operate")
    @Operation(summary = "桌台操作：换桌/并桌/分桌/清台")
    @PreAuthorize("@ss.hasPermission('store:table:operate')")
    public CommonResult<Boolean> operate(@Valid @RequestBody TableOperateReqVO reqVO) {
        tableService.operate(reqVO);
        return success(true);
    }

    @PutMapping("/qrcode/reset")
    @Operation(summary = "重置桌码（旧码失效）")
    @Parameter(name = "tableId", description = "桌台id", required = true)
    @PreAuthorize("@ss.hasPermission('store:table:qrcode')")
    public CommonResult<String> resetQrToken(@RequestParam("tableId") Long tableId) {
        return success(tableService.resetQrToken(tableId));
    }

    @GetMapping("/qrcode")
    @Operation(summary = "获得单个桌码图片（PNG base64）")
    @Parameter(name = "tableId", description = "桌台id", required = true)
    @PreAuthorize("@ss.hasPermission('store:table:qrcode')")
    public CommonResult<TableQrcodeRespVO> getQrcode(@RequestParam("tableId") Long tableId) {
        return success(tableQrcodeService.getQrcode(tableId));
    }

    @GetMapping("/qrcode/batch-export")
    @Operation(summary = "批量导出桌码 zip")
    @Parameter(name = "shopId", description = "门店id", example = "1")
    @PreAuthorize("@ss.hasPermission('store:table:qrcode')")
    public void batchExportQrcode(@RequestParam(value = "shopId", required = false) Long shopId,
                                  HttpServletResponse response) throws IOException {
        tableQrcodeService.batchExport(shopId, response);
    }

}

package co.yixiang.yshop.module.shop.controller.admin.shopads;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.*;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;

import jakarta.validation.constraints.*;
import jakarta.validation.*;
import java.util.*;
import java.io.IOException;

import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.common.pojo.CommonResult;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

import co.yixiang.yshop.framework.excel.core.util.ExcelUtils;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;


import co.yixiang.yshop.module.shop.controller.admin.shopads.vo.*;
import co.yixiang.yshop.module.shop.dal.dataobject.shopads.ShopAdsDO;
import co.yixiang.yshop.module.shop.convert.shopads.ShopAdsConvert;
import co.yixiang.yshop.module.shop.service.shopads.ShopAdsService;

@Tag(name = "管理后台 - 广告图管理")
@RestController
@RequestMapping("/shop/ads")
@Validated
public class ShopAdsController {

    @Resource
    private ShopAdsService adsService;

    @PostMapping("/create")
    @Operation(summary = "创建广告图管理")
    @PreAuthorize("@ss.hasAnyPermissions('shop:ads:create', 'store:shop:update')")
    public CommonResult<Long> createAds(@Valid @RequestBody ShopAdsCreateReqVO createReqVO) {
        checkShopScope(createReqVO.getShopId());
        return success(adsService.createAds(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新广告图管理")
    @PreAuthorize("@ss.hasAnyPermissions('shop:ads:update', 'store:shop:update')")
    public CommonResult<Boolean> updateAds(@Valid @RequestBody ShopAdsUpdateReqVO updateReqVO) {
        checkAdsShopScope(updateReqVO.getId());
        checkShopScope(updateReqVO.getShopId());
        adsService.updateAds(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除广告图管理")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasAnyPermissions('shop:ads:delete', 'store:shop:update')")
    public CommonResult<Boolean> deleteAds(@RequestParam("id") Long id) {
        checkAdsShopScope(id);
        adsService.deleteAds(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得广告图管理")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('shop:ads:query', 'store:shop:update')")
    public CommonResult<ShopAdsRespVO> getAds(@RequestParam("id") Long id) {
        ShopAdsDO ads = adsService.getAds(id);
        checkShopScope(ads.getShopId());
        return success(ShopAdsConvert.INSTANCE.convert(ads));
    }

    @GetMapping("/list")
    @Operation(summary = "获得广告图管理列表")
    @Parameter(name = "ids", description = "编号列表", required = true, example = "1024,2048")
    @PreAuthorize("@ss.hasAnyPermissions('shop:ads:query', 'store:shop:update')")
    public CommonResult<List<ShopAdsRespVO>> getAdsList(@RequestParam("ids") Collection<Long> ids) {
        List<ShopAdsDO> list = adsService.getAdsList(ids);
        list.forEach(ads -> checkShopScope(ads.getShopId()));
        return success(ShopAdsConvert.INSTANCE.convertList(list));
    }

    @GetMapping("/page")
    @Operation(summary = "获得广告图管理分页")
    @PreAuthorize("@ss.hasAnyPermissions('shop:ads:query', 'store:shop:update')")
    public CommonResult<PageResult<ShopAdsRespVO>> getAdsPage(@Valid ShopAdsPageReqVO pageVO) {
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        if (shopId != null && shopId > 0) pageVO.setShopId(String.valueOf(shopId));
        PageResult<ShopAdsDO> pageResult = adsService.getAdsPage(pageVO);
        return success(ShopAdsConvert.INSTANCE.convertPage(pageResult));
    }

    private void checkShopScope(String shopId) {
        Long allowedShopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        if (allowedShopId != null && allowedShopId > 0 && !String.valueOf(allowedShopId).equals(shopId)) {
            throw new ServiceException(403, "不能管理其他门店的首页轮播图");
        }
    }

    private void checkAdsShopScope(Long id) {
        ShopAdsDO ads = adsService.getAds(id);
        if (ads != null) checkShopScope(ads.getShopId());
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出广告图管理 Excel")
    @PreAuthorize("@ss.hasPermission('shop:ads:export')")
    public void exportAdsExcel(@Valid ShopAdsExportReqVO exportReqVO,
              HttpServletResponse response) throws IOException {
        List<ShopAdsDO> list = adsService.getAdsList(exportReqVO);
        // 导出 Excel
        List<ShopAdsExcelVO> datas = ShopAdsConvert.INSTANCE.convertList02(list);
        ExcelUtils.write(response, "广告图管理.xls", "数据", ShopAdsExcelVO.class, datas);
    }

}

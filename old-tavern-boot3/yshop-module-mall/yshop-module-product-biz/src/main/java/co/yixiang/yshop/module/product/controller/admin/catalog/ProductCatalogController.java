package co.yixiang.yshop.module.product.controller.admin.catalog;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.product.controller.admin.catalog.vo.ProductCatalogVO.*;
import co.yixiang.yshop.module.product.controller.admin.storeproduct.vo.StoreProductPageReqVO;
import co.yixiang.yshop.module.product.controller.admin.catalog.vo.CategoryProductRespVO;
import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import org.springframework.beans.BeanUtils;
import java.util.List;
import java.util.stream.Collectors;
import co.yixiang.yshop.module.product.service.storeproduct.ProductCatalogService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/product/catalog")
public class ProductCatalogController {
    @Resource
    private ProductCatalogService service;

    @GetMapping("/category-page")
    @PreAuthorize("@ss.hasPermission('shop:store-product:query')")
    public CommonResult<PageResult<CategoryProductRespVO>> categoryPage(@Valid StoreProductPageReqVO request) {
        PageResult<StoreProductDO> page = service.categoryPage(request);
        List<CategoryProductRespVO> rows = page.getList().stream().map(product -> {
            CategoryProductRespVO row = new CategoryProductRespVO();
            BeanUtils.copyProperties(product, row);
            return row;
        }).collect(Collectors.toList());
        return success(new PageResult<>(rows, page.getTotal()));
    }

    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('shop:store-product:query')")
    public CommonResult<PageResult<Detail>> page(@Valid StoreProductPageReqVO request) {
        return success(service.page(request));
    }

    @GetMapping("/get")
    @PreAuthorize("@ss.hasPermission('shop:store-product:query')")
    public CommonResult<Detail> get(@RequestParam Long id) {
        return success(service.get(id));
    }

    @PutMapping("/images")
    @PreAuthorize("@ss.hasPermission('shop:store-product:update')")
    public CommonResult<Boolean> images(@Valid @RequestBody Images request) {
        service.saveImages(request);
        return success(true);
    }

    @PutMapping("/tags")
    @PreAuthorize("@ss.hasPermission('shop:store-product:update')")
    public CommonResult<Boolean> tags(@Valid @RequestBody Tags request) {
        service.saveTags(request);
        return success(true);
    }

    @PutMapping("/costs")
    @PreAuthorize("@ss.hasPermission('shop:store-product:update')")
    public CommonResult<Boolean> costs(@Valid @RequestBody Costs request) {
        service.saveCosts(request);
        return success(true);
    }
}


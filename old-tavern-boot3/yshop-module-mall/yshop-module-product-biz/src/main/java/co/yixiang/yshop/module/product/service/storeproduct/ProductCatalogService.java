package co.yixiang.yshop.module.product.service.storeproduct;

import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.mybatis.core.query.LambdaQueryWrapperX;
import co.yixiang.yshop.module.product.controller.admin.category.vo.ProductCategoryListReqVO;
import co.yixiang.yshop.module.product.dal.dataobject.category.ProductCategoryDO;
import co.yixiang.yshop.module.product.dal.mysql.category.ProductCategoryMapper;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.product.controller.admin.catalog.vo.ProductCatalogVO.*;
import co.yixiang.yshop.module.product.controller.admin.storeproduct.vo.StoreProductPageReqVO;
import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.dal.dataobject.storeproductattrvalue.StoreProductAttrValueDO;
import co.yixiang.yshop.module.product.dal.mysql.storeproduct.StoreProductMapper;
import co.yixiang.yshop.module.product.dal.mysql.storeproductattrvalue.StoreProductAttrValueMapper;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.product.enums.ErrorCodeConstants.*;

@Service
public class ProductCatalogService {
    @Resource
    private StoreProductMapper productMapper;
    @Resource
    private StoreProductAttrValueMapper skuMapper;
    @Resource
    private ProductCategoryMapper categoryMapper;

    public PageResult<StoreProductDO> categoryPage(StoreProductPageReqVO request) {
        LambdaQueryWrapperX<StoreProductDO> query = new LambdaQueryWrapperX<>();
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        if (shopId != null && shopId > 0) query.eq(StoreProductDO::getShopId, shopId);
        query.likeIfPresent(StoreProductDO::getStoreName, request.getStoreName())
                .likeIfPresent(StoreProductDO::getShopName, request.getShopName())
                .eqIfPresent(StoreProductDO::getIsPostage, request.getIsPostage())
                .eqIfPresent(StoreProductDO::getIsShow, request.getIsShow())
                .orderByDesc(StoreProductDO::getId);
        if (request.getCateId() != null && !request.getCateId().isBlank()) {
            List<ProductCategoryDO> categories = categoryMapper.selectList(new ProductCategoryListReqVO());
            List<Long> ids = categoryIds(categories, Long.valueOf(request.getCateId()));
            if (ids.isEmpty()) return new PageResult<>(Collections.emptyList(), 0L);
            query.in(StoreProductDO::getCateId, ids);
        }
        return productMapper.selectPage(request, query);
    }

    static List<Long> categoryIds(List<ProductCategoryDO> categories, Long selectedId) {
        ProductCategoryDO selected = categories.stream().filter(c -> selectedId.equals(c.getId()))
                .findFirst().orElse(null);
        if (selected == null) return Collections.emptyList();
        return categories.stream().filter(c -> selectedId.equals(c.getId())
                        || (selectedId.equals(c.getParentId()) && Objects.equals(selected.getShopId(), c.getShopId())))
                .map(ProductCategoryDO::getId).collect(Collectors.toList());
    }

    public PageResult<Detail> page(StoreProductPageReqVO request) {
        PageResult<StoreProductDO> page = productMapper.selectPage(request);
        return new PageResult<>(page.getList().stream().map(this::detail).collect(Collectors.toList()), page.getTotal());
    }

    public Detail get(Long id) {
        Detail result = detail(requireProduct(id));
        result.setSkus(skuMapper.selectList(new LambdaQueryWrapper<StoreProductAttrValueDO>()
                .eq(StoreProductAttrValueDO::getProductId, id).orderByAsc(StoreProductAttrValueDO::getId))
                .stream().map(row -> {
                    Sku sku = new Sku();
                    BeanUtils.copyProperties(row, sku);
                    return sku;
                }).collect(Collectors.toList()));
        return result;
    }

    public void saveImages(Images request) {
        requireProduct(request.getId());
        String finished = String.join(",", request.getFinishedImages());
        String process = String.join(",", request.getProcessImages());
        String ingredients = JSON.toJSONString(request.getIngredientImages());
        if (finished.length() > 2000 || process.length() > 1000 || ingredients.length() > 3000) {
            throw exception(PARAM_ERROR);
        }
        StoreProductDO update = new StoreProductDO();
        update.setId(request.getId());
        update.setImage(request.getImage());
        update.setSliderImage(finished);
        update.setIngredientPics(ingredients);
        update.setMakePics(process);
        productMapper.updateById(update);
    }

    public void saveTags(Tags request) {
        requireProduct(request.getId());
        StoreProductDO update = new StoreProductDO();
        update.setId(request.getId());
        update.setRecommendTags(String.join(",", new LinkedHashSet<>(request.getTags())));
        productMapper.updateById(update);
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveCosts(Costs request) {
        requireProduct(request.getId());
        List<StoreProductAttrValueDO> rows = skuMapper.selectList(new LambdaQueryWrapper<StoreProductAttrValueDO>()
                .eq(StoreProductAttrValueDO::getProductId, request.getId()).last("FOR UPDATE"));
        Set<Long> ids = rows.stream().map(StoreProductAttrValueDO::getId).collect(Collectors.toSet());
        Set<Long> submitted = request.getSkus().stream().map(Cost::getId).collect(Collectors.toSet());
        // 规格已改变或提交了其他商品的规格时，要求重新加载，避免串写成本。
        if (submitted.size() != request.getSkus().size() || !ids.equals(submitted)) {
            throw exception(PARAM_ERROR);
        }
        for (Cost cost : request.getSkus()) {
            StoreProductAttrValueDO update = new StoreProductAttrValueDO();
            update.setId(cost.getId());
            update.setCost(cost.getCost());
            skuMapper.updateById(update);
        }
        BigDecimal minimum = request.getSkus().stream().map(Cost::getCost).min(BigDecimal::compareTo).orElseThrow();
        StoreProductDO update = new StoreProductDO();
        update.setId(request.getId());
        update.setCost(minimum);
        productMapper.updateById(update);
    }

    private StoreProductDO requireProduct(Long id) {
        StoreProductDO product = productMapper.selectById(id);
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        if (product == null || (shopId != null && shopId > 0
                && (product.getShopId() == null || !shopId.equals(product.getShopId().longValue())))) {
            throw exception(STORE_PRODUCT_NOT_EXISTS);
        }
        return product;
    }

    private Detail detail(StoreProductDO product) {
        Detail result = new Detail();
        BeanUtils.copyProperties(product, result);
        result.setFinishedImages(readImages(product.getSliderImage()));
        result.setIngredientImages(readImages(product.getIngredientPics()));
        result.setProcessImages(readImages(product.getMakePics()));
        result.setTags(readImages(product.getRecommendTags()));
        return result;
    }

    static List<String> readImages(String value) {
        if (value == null || value.isBlank()) {
            return Collections.emptyList();
        }
        // 兼容设计文档的 JSON 数组与旧表单保存的逗号分隔数据。
        if (value.trim().startsWith("[")) {
            return JSON.parseArray(value, String.class);
        }
        return Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toList());
    }
}


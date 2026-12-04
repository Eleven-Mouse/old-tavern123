package co.yixiang.yshop.module.product.service.storeproduct;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.product.controller.admin.preparation.ProductPreparationController.Materials;
import co.yixiang.yshop.module.product.dal.dataobject.preparation.ProductPreparationDO;
import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.dal.mysql.preparation.ProductPreparationMapper;
import co.yixiang.yshop.module.product.dal.mysql.storeproduct.StoreProductMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.alibaba.fastjson.JSON;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import co.yixiang.yshop.module.store.api.tablet.TabletSyncApi;

@Service
@RequiredArgsConstructor
public class ProductPreparationService {
    private final StoreProductMapper products;
    private final ProductPreparationMapper preparation;
    private final TabletSyncApi tabletSync;

    public Materials get(Long id) {
        StoreProductDO product = require(id, false);
        Materials result = new Materials();
        result.setProductId(id); result.setIngredients(product.getIngredients() == null ? "" : product.getIngredients());
        result.setIngredientImages(ProductCatalogService.readImages(product.getIngredientPics()));
        result.setProcessImages(ProductCatalogService.readImages(product.getMakePics()));
        ProductPreparationDO row = preparation.selectOne(ProductPreparationDO::getProductId, id);
        result.setSteps(row == null ? "" : row.getSteps());
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(Materials req) {
        StoreProductDO product = require(req.getProductId(), true);
        if (req.getIngredientImages().stream().anyMatch(v -> !safe(v)) || req.getProcessImages().stream().anyMatch(v -> !safe(v))) {
            throw new ServiceException(400, "图片必须是 HTTP(S) 或站内路径");
        }
        String ingredientPics = JSON.toJSONString(req.getIngredientImages());
        String makePics = String.join(",", req.getProcessImages());
        if (ingredientPics.length() > 3000 || makePics.length() > 1000) throw new ServiceException(400, "图片地址总长度超限");
        StoreProductDO update = new StoreProductDO();
        update.setId(req.getProductId()); update.setIngredients(req.getIngredients());
        update.setIngredientPics(ingredientPics); update.setMakePics(makePics); products.updateById(update);
        ProductPreparationDO row = preparation.selectOne(ProductPreparationDO::getProductId, req.getProductId());
        if (row == null) {
            row = new ProductPreparationDO(); row.setProductId(req.getProductId()); row.setSteps(req.getSteps()); preparation.insert(row);
        } else {
            row.setSteps(req.getSteps()); preparation.updateById(row);
        }
        if (product.getShopId() != null) tabletSync.refresh(product.getShopId().longValue());
    }

    private boolean safe(String value) {
        return value.startsWith("https://") || value.startsWith("http://") || (value.startsWith("/") && !value.startsWith("//"));
    }

    private StoreProductDO require(Long id, boolean lock) {
        StoreProductDO product = products.selectOne(new LambdaQueryWrapper<StoreProductDO>().eq(StoreProductDO::getId, id)
                .last(lock ? "FOR UPDATE" : ""));
        Long shop = SecurityFrameworkUtils.getLoginUser().getShopId();
        if (product == null || (shop != null && shop > 0 && (product.getShopId() == null || !shop.equals(product.getShopId().longValue())))) {
            throw new ServiceException(404, "商品不存在或不属于当前门店");
        }
        return product;
    }
}


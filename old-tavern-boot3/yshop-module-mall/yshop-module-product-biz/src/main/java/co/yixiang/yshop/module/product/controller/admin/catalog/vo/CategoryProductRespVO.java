package co.yixiang.yshop.module.product.controller.admin.catalog.vo;

import co.yixiang.yshop.module.product.controller.admin.storeproduct.vo.StoreProductRespVO;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class CategoryProductRespVO extends StoreProductRespVO {
    private String cateId;
}

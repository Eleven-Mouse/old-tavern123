package co.yixiang.yshop.module.product.service.storeproduct;

import co.yixiang.yshop.module.product.dal.dataobject.category.ProductCategoryDO;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ProductCategoryPageTest {
    private final List<ProductCategoryDO> categories = List.of(
            category(1L, 0L, 2), category(2L, 1L, 2), category(3L, 1L, 2),
            category(4L, 0L, 2), category(5L, 1L, 3));

    @Test
    void parentIncludesDirectProductsAndChildrenFromTheSameShop() {
        assertEquals(List.of(1L, 2L, 3L), ProductCatalogService.categoryIds(categories, 1L));
    }

    @Test
    void childAndUnrelatedParentOnlyIncludeThemselves() {
        assertEquals(List.of(2L), ProductCatalogService.categoryIds(categories, 2L));
        assertEquals(List.of(4L), ProductCatalogService.categoryIds(categories, 4L));
    }

    @Test
    void missingOrInaccessibleCategoryDoesNotReturnAllProducts() {
        assertEquals(List.of(), ProductCatalogService.categoryIds(categories, 99L));
    }

    private ProductCategoryDO category(Long id, Long parentId, Integer shopId) {
        return ProductCategoryDO.builder().id(id).parentId(parentId).shopId(shopId).build();
    }
}

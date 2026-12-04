package co.yixiang.yshop.module.product.service.storeproduct;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.product.controller.admin.catalog.vo.ProductCatalogVO.*;
import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.dal.dataobject.storeproductattrvalue.StoreProductAttrValueDO;
import co.yixiang.yshop.module.product.dal.mysql.storeproduct.StoreProductMapper;
import co.yixiang.yshop.module.product.dal.mysql.storeproductattrvalue.StoreProductAttrValueMapper;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProductCatalogServiceTest {
    private final StoreProductMapper products = mock(StoreProductMapper.class);
    private final StoreProductAttrValueMapper skus = mock(StoreProductAttrValueMapper.class);
    private final ProductCatalogService service = new ProductCatalogService();

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "productMapper", products);
        ReflectionTestUtils.setField(service, "skuMapper", skus);
        LoginUser user = new LoginUser();
        user.setShopId(1L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
        when(products.selectById(10L)).thenReturn(StoreProductDO.builder().id(10L).shopId(1).build());
    }

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsAnotherShopBeforeWriting() {
        when(products.selectById(10L)).thenReturn(StoreProductDO.builder().id(10L).shopId(2).build());
        Tags tags = new Tags();
        tags.setId(10L);
        tags.setTags(List.of("招牌"));
        assertThrows(ServiceException.class, () -> service.saveTags(tags));
        verify(products, never()).updateById(any(StoreProductDO.class));
    }

    @Test
    void rejectsForeignOrStaleSkuBeforeWriting() {
        when(skus.selectList(any(Wrapper.class))).thenReturn(List.of(
                StoreProductAttrValueDO.builder().id(1L).productId(10L).build()));
        Costs request = costs(cost(99L, "2.50"));
        assertThrows(ServiceException.class, () -> service.saveCosts(request));
        verify(skus, never()).updateById(any(StoreProductAttrValueDO.class));
        verify(products, never()).updateById(any(StoreProductDO.class));
    }

    @Test
    void savesPreciseSkuCostsAndProductMinimumWithoutChangingStock() {
        when(skus.selectList(any(Wrapper.class))).thenReturn(List.of(
                StoreProductAttrValueDO.builder().id(1L).productId(10L).build(),
                StoreProductAttrValueDO.builder().id(2L).productId(10L).build()));
        service.saveCosts(costs(cost(1L, "12.34"), cost(2L, "0.00")));
        ArgumentCaptor<StoreProductAttrValueDO> updates = ArgumentCaptor.forClass(StoreProductAttrValueDO.class);
        verify(skus, times(2)).updateById(updates.capture());
        assertEquals(new BigDecimal("12.34"), updates.getAllValues().get(0).getCost());
        assertNull(updates.getAllValues().get(0).getStock());
        ArgumentCaptor<StoreProductDO> product = ArgumentCaptor.forClass(StoreProductDO.class);
        verify(products).updateById(product.capture());
        assertEquals(new BigDecimal("0.00"), product.getValue().getCost());
        assertNull(product.getValue().getPrice());
    }

    @Test
    void clearsTagsExplicitly() {
        Tags request = new Tags();
        request.setId(10L);
        request.setTags(List.of());
        service.saveTags(request);
        ArgumentCaptor<StoreProductDO> update = ArgumentCaptor.forClass(StoreProductDO.class);
        verify(products).updateById(update.capture());
        assertEquals("", update.getValue().getRecommendTags());
    }

    @Test
    void readsBothHistoricalImageFormats() {
        assertEquals(List.of("a", "b"), ProductCatalogService.readImages("[\"a\",\"b\"]"));
        assertEquals(List.of("a", "b"), ProductCatalogService.readImages("a,b"));
        assertEquals(List.of(), ProductCatalogService.readImages(null));
    }

    @Test
    void validatesCostPrecisionAndNegativeAmounts() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertFalse(validator.validate(costs(cost(1L, "-0.01"))).isEmpty());
            assertFalse(validator.validate(costs(cost(1L, "1.001"))).isEmpty());
            assertFalse(validator.validate(costs(cost(1L, "1000000.00"))).isEmpty());
            assertTrue(validator.validate(costs(cost(1L, "0.00"))).isEmpty());
        }
    }

    private Costs costs(Cost... items) {
        Costs request = new Costs();
        request.setId(10L);
        request.setSkus(List.of(items));
        return request;
    }

    private Cost cost(Long id, String value) {
        Cost cost = new Cost();
        cost.setId(id);
        cost.setCost(new BigDecimal(value));
        return cost;
    }
}


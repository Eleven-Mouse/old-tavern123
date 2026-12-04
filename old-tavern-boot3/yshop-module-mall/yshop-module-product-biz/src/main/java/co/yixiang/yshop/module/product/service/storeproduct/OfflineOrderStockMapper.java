package co.yixiang.yshop.module.product.service.storeproduct;

import org.apache.ibatis.annotations.*;
import java.math.BigDecimal;

@Mapper
public interface OfflineOrderStockMapper {
    @Select("SELECT stock FROM yshop_store_product WHERE id=#{id} AND deleted=0 AND is_show=1 FOR UPDATE")
    Integer lockStock(Long id);
    @Select("SELECT price FROM yshop_store_product_attr_value WHERE product_id=#{id} AND sku=#{sku} FOR UPDATE")
    BigDecimal lockPrice(@Param("id") Long id, @Param("sku") String sku);
    @Select("SELECT stock FROM yshop_store_product WHERE id=#{id} FOR UPDATE")
    Integer currentStock(Long id);
}

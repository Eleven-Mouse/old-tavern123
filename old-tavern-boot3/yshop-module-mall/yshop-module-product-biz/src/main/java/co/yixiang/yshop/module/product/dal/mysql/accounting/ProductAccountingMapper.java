package co.yixiang.yshop.module.product.dal.mysql.accounting;

import co.yixiang.yshop.module.product.api.accounting.ProductAccountingApi;
import org.apache.ibatis.annotations.*;

@Mapper
public interface ProductAccountingMapper {
    @Select("SELECT v.cost AS unit_cost,p.cate_id AS category_id,p.unit_name FROM yshop_store_product p "
            + "LEFT JOIN yshop_store_product_attr_value v ON v.product_id=p.id AND v.sku=#{sku} "
            + "WHERE p.id=#{id} AND p.deleted=0")
    ProductAccountingApi.Snapshot snapshot(@Param("id") Long id,@Param("sku") String sku);
    @Select("SELECT id AS product_id,store_name AS name,cate_id AS category_id FROM yshop_store_product WHERE shop_id=#{shop} AND is_show=1 AND deleted=0 ORDER BY id")
    java.util.List<ProductAccountingApi.Product> onSale(@Param("shop") Long shop);
}

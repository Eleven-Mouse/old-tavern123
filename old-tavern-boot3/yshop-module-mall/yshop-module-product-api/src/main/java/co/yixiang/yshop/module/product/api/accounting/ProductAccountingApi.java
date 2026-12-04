package co.yixiang.yshop.module.product.api.accounting;

import java.math.BigDecimal;

/** 在新明细生成时读取销售规格的成本与单位，历史报表不得回查替代快照。 */
public interface ProductAccountingApi {
    record Snapshot(BigDecimal unitCost, String categoryId, String unitName) {}
    record Product(Long productId,String name,String categoryId) {}
    Snapshot getSnapshot(Long productId, String sku);
    java.util.List<Product> listOnSale(Long shopId);
}

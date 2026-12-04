package co.yixiang.yshop.module.product.api.accounting;

import co.yixiang.yshop.module.product.dal.mysql.accounting.ProductAccountingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ProductAccountingApiImpl implements ProductAccountingApi {
    private final ProductAccountingMapper mapper;
    public Snapshot getSnapshot(Long productId,String sku) { return mapper.snapshot(productId,sku); }
    public java.util.List<Product> listOnSale(Long shopId) { return mapper.onSale(shopId); }
}

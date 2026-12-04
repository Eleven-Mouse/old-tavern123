package co.yixiang.yshop.module.product.service.storeproduct;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.product.api.stock.OfflineOrderStockApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.*;

@Service @RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class OfflineOrderStockService implements OfflineOrderStockApi {
    private final OfflineOrderStockMapper mapper;
    @Override public List<Snapshot> lockAndValidate(List<Selection> selections) {
        Map<Long, Integer> quantities = new TreeMap<>();
        for (var line : selections) quantities.merge(line.productId(), line.quantity(), Math::addExact);
        List<Snapshot> snapshots = new ArrayList<>();
        for (var quantity : quantities.entrySet()) {
            Integer before = mapper.lockStock(quantity.getKey());
            if (before == null || before < quantity.getValue()) throw fail("商品已失效或库存不足，请人工处理待提交请求");
            snapshots.add(new Snapshot(quantity.getKey(), before, quantity.getValue()));
        }
        for (var line : selections.stream().sorted(Comparator.comparing(Selection::productId).thenComparing(Selection::spec)).toList()) {
            var price = mapper.lockPrice(line.productId(), line.spec().replace('|', ','));
            if (price == null || price.compareTo(line.expectedPrice()) != 0) throw fail("原规格已失效或价格已变化，未下单，请重新确认");
        }
        return snapshots;
    }
    @Override public void requireConsumed(List<Snapshot> snapshots) {
        for (var before : snapshots) {
            Integer current = mapper.currentStock(before.productId());
            if (current == null || current != before.beforeStock() - before.quantity())
                throw new ServiceException(503, "库存处理未确认，订单未提交，请保留原请求并重试");
        }
    }
    private ServiceException fail(String text) { return new ServiceException(409, text); }
}

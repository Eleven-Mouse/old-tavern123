package co.yixiang.yshop.module.order.service.analysis;

import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.controller.admin.analysis.vo.OrderAnalysisExportExcelVO;
import co.yixiang.yshop.module.order.controller.admin.analysis.vo.OrderAnalysisQueryReqVO;
import co.yixiang.yshop.module.order.controller.admin.analysis.vo.ProductRankQueryReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.service.storeproduct.StoreProductService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OrderAnalysisServiceImpl implements OrderAnalysisService {
    @Resource private StoreOrderMapper orderMapper;
    @Resource private StoreOrderCartInfoMapper itemMapper;
    @Resource private StoreProductService productService;

    @Override
    public List<Map<String, Object>> weekSales(OrderAnalysisQueryReqVO query) {
        LocalDateTime end = end(query);
        LocalDateTime start = end.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay();
        LocalDateTime lastStart = start.minusWeeks(1);
        Map<Long, ProductStat> current = productStats(query, start, end);
        Map<Long, ProductStat> previous = productStats(query, lastStart, start.minusNanos(1));
        return current.values().stream().sorted(Comparator.comparing(ProductStat::quantity).reversed()).map(stat -> {
            ProductStat before = previous.get(stat.productId());
            Map<String, Object> row = productRow(stat);
            row.put("lastWeekQuantity", before == null ? 0 : before.quantity());
            row.put("weekOnWeek", before == null || before.quantity() == 0 ? null : percent(stat.quantity() - before.quantity(), before.quantity()));
            return row;
        }).toList();
    }

    @Override
    public Map<String, Object> monthSales(OrderAnalysisQueryReqVO query) {
        LocalDateTime end = end(query);
        LocalDateTime start = end.toLocalDate().withDayOfMonth(1).atStartOfDay();
        List<StoreOrderDO> orders = orders(query, start, end);
        Map<String, Object> result = new HashMap<>();
        result.put("startTime", start);
        result.put("endTime", end);
        result.put("orderCount", orders.size());
        result.put("salesAmount", orders.stream().map(StoreOrderDO::getPayPrice).filter(v -> v != null).reduce(BigDecimal.ZERO, BigDecimal::add));
        result.put("grossProfit", orders.stream().map(order -> amount(order.getPayPrice()).subtract(amount(order.getCost()))).reduce(BigDecimal.ZERO, BigDecimal::add));
        result.put("cupCount", items(orders, query).stream().map(StoreOrderCartInfoDO::getNumber).filter(v -> v != null).reduce(0, Integer::sum));
        return result;
    }

    @Override
    public List<Map<String, Object>> productAnalysis(OrderAnalysisQueryReqVO query) {
        return productStats(query, start(query), end(query)).values().stream()
                .sorted(Comparator.comparing(ProductStat::quantity).reversed()).map(this::productRow).toList();
    }

    @Override
    public List<Map<String, Object>> productRank(ProductRankQueryReqVO query) {
        Map<Long, ProductStat> stats = productStats(query, start(query), end(query));
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        return productService.list(new LambdaQueryWrapper<StoreProductDO>()
                        .eq(StoreProductDO::getIsShow, 1)
                        .eq(shopId != null && shopId > 0, StoreProductDO::getShopId, shopId)
                        .eq(query.getProductId() != null, StoreProductDO::getId, query.getProductId())
                        .eq(query.getCategoryId() != null && !query.getCategoryId().isBlank(), StoreProductDO::getCateId, query.getCategoryId()))
                .stream().map(product -> stats.getOrDefault(product.getId(), new ProductStat(product.getId(), product.getStoreName(), 0, BigDecimal.ZERO)))
                .sorted(Comparator.comparing(ProductStat::quantity, "hot".equals(query.getRankType()) ? Comparator.reverseOrder() : Comparator.naturalOrder())
                        .thenComparing(ProductStat::salesAmount, "hot".equals(query.getRankType()) ? Comparator.reverseOrder() : Comparator.naturalOrder()))
                .map(this::productRow).toList();
    }

    @Override
    public List<Map<String, Object>> tableAnalysis(OrderAnalysisQueryReqVO query) {
        Map<Long, List<StoreOrderDO>> groups = orders(query, start(query), end(query)).stream()
                .filter(order -> order.getTableId() != null).collect(Collectors.groupingBy(StoreOrderDO::getTableId));
        return groups.values().stream().map(group -> {
            StoreOrderDO first = group.get(0);
            Map<String, Object> row = new HashMap<>();
            row.put("tableId", first.getTableId()); row.put("tableCode", first.getTableCode());
            row.put("orderCount", group.size());
            BigDecimal sales = group.stream().map(StoreOrderDO::getPayPrice).map(this::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            row.put("salesAmount", sales); row.put("averageAmount", sales.divide(BigDecimal.valueOf(group.size()), 2, java.math.RoundingMode.HALF_UP));
            row.put("cupCount", items(group, query).stream().map(StoreOrderCartInfoDO::getNumber).filter(v -> v != null).reduce(0, Integer::sum));
            row.put("peakHour", group.stream().collect(Collectors.groupingBy(o -> o.getCreateTime().getHour(), Collectors.counting())).entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null));
            return row;
        }).sorted(Comparator.comparing(row -> (BigDecimal) row.get("salesAmount"), Comparator.reverseOrder())).toList();
    }

    @Override
    public List<Map<String, Object>> serverAnalysis(OrderAnalysisQueryReqVO query) {
        return orders(query, start(query), end(query)).stream().filter(order -> order.getServerId() != null)
                .collect(Collectors.groupingBy(StoreOrderDO::getServerId)).entrySet().stream().map(entry -> {
                    Map<String, Object> row = new HashMap<>(); row.put("serverId", entry.getKey()); row.put("orderCount", entry.getValue().size());
                    row.put("guidedOrderAmount", entry.getValue().stream().map(StoreOrderDO::getPayPrice).map(this::amount).reduce(BigDecimal.ZERO, BigDecimal::add));
                    row.put("memberBindingCount", entry.getValue().stream().map(StoreOrderDO::getUid).filter(uid -> uid != null && uid > 0).distinct().count());
                    return row;
                }).sorted(Comparator.comparing(row -> (BigDecimal) row.get("guidedOrderAmount"), Comparator.reverseOrder())).toList();
    }

    @Override
    public List<OrderAnalysisExportExcelVO> exportRows(OrderAnalysisQueryReqVO query) {
        List<StoreOrderDO> orders = orders(query, start(query), end(query));
        Map<Long, StoreOrderDO> orderMap = orders.stream().collect(Collectors.toMap(StoreOrderDO::getId, Function.identity()));
        Map<Long, StoreProductDO> products = products(items(orders, query));
        return items(orders, query).stream().map(item -> {
            StoreOrderDO order = orderMap.get(item.getOid()); StoreProductDO product = products.get(item.getProductId());
            OrderAnalysisExportExcelVO row = new OrderAnalysisExportExcelVO();
            row.setCreateTime(order.getCreateTime()); row.setOrderId(order.getOrderId()); row.setCategoryId(product == null ? null : product.getCateId());
            row.setProductName(item.getTitle()); row.setSpec(item.getSpec()); row.setQuantity(item.getNumber()); row.setAmount(amount(item.getPrice()).multiply(BigDecimal.valueOf(item.getNumber() == null ? 0 : item.getNumber())));
            row.setTableCode(order.getTableCode()); row.setServerId(order.getServerId()); return row;
        }).toList();
    }

    private Map<Long, ProductStat> productStats(OrderAnalysisQueryReqVO query, LocalDateTime start, LocalDateTime end) {
        return items(orders(query, start, end), query).stream().collect(Collectors.groupingBy(StoreOrderCartInfoDO::getProductId)).entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, entry -> {
            StoreOrderCartInfoDO first = entry.getValue().get(0); int quantity = entry.getValue().stream().map(StoreOrderCartInfoDO::getNumber).filter(v -> v != null).reduce(0, Integer::sum);
            BigDecimal sales = entry.getValue().stream().map(item -> amount(item.getPrice()).multiply(BigDecimal.valueOf(item.getNumber() == null ? 0 : item.getNumber()))).reduce(BigDecimal.ZERO, BigDecimal::add);
            return new ProductStat(first.getProductId(), first.getTitle(), quantity, sales);
        }));
    }

    private Map<String, Object> productRow(ProductStat stat) { Map<String, Object> row = new HashMap<>(); row.put("productId", stat.productId()); row.put("productName", stat.productName()); row.put("quantity", stat.quantity()); row.put("salesAmount", stat.salesAmount()); return row; }
    private List<StoreOrderDO> orders(OrderAnalysisQueryReqVO query, LocalDateTime start, LocalDateTime end) {
        LambdaQueryWrapper<StoreOrderDO> wrapper = new LambdaQueryWrapper<StoreOrderDO>().eq(StoreOrderDO::getPaid, 1).eq(StoreOrderDO::getRefundStatus, 0).ne(StoreOrderDO::getIsSystemDel, 1).between(StoreOrderDO::getCreateTime, start, end).eq(query.getTableId() != null, StoreOrderDO::getTableId, query.getTableId()).eq(query.getServerId() != null, StoreOrderDO::getServerId, query.getServerId());
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId(); if (shopId != null && shopId > 0) wrapper.eq(StoreOrderDO::getShopId, shopId); return orderMapper.selectList(wrapper);
    }
    private List<StoreOrderCartInfoDO> items(Collection<StoreOrderDO> orders, OrderAnalysisQueryReqVO query) {
        if (orders.isEmpty()) return List.of(); List<StoreOrderCartInfoDO> items = itemMapper.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>().in(StoreOrderCartInfoDO::getOid, orders.stream().map(StoreOrderDO::getId).toList()).eq(query.getProductId() != null, StoreOrderCartInfoDO::getProductId, query.getProductId()));
        if (query.getCategoryId() == null || query.getCategoryId().isBlank()) return items; Map<Long, StoreProductDO> products = products(items); return items.stream().filter(item -> products.containsKey(item.getProductId()) && query.getCategoryId().equals(products.get(item.getProductId()).getCateId())).toList();
    }
    private Map<Long, StoreProductDO> products(Collection<StoreOrderCartInfoDO> items) { Set<Long> ids = items.stream().map(StoreOrderCartInfoDO::getProductId).filter(java.util.Objects::nonNull).collect(Collectors.toSet()); return ids.isEmpty() ? Map.of() : productService.listByIds(ids).stream().collect(Collectors.toMap(StoreProductDO::getId, Function.identity())); }
    private LocalDateTime start(OrderAnalysisQueryReqVO query) { return query.getCreateTime() == null || query.getCreateTime().length == 0 || query.getCreateTime()[0] == null ? LocalDateTime.now().minusDays(30) : query.getCreateTime()[0]; }
    private LocalDateTime end(OrderAnalysisQueryReqVO query) { return query.getCreateTime() == null || query.getCreateTime().length < 2 || query.getCreateTime()[1] == null ? LocalDateTime.now() : query.getCreateTime()[1]; }
    private BigDecimal amount(BigDecimal value) { return value == null ? BigDecimal.ZERO : value; }
    private BigDecimal percent(int change, int base) { return BigDecimal.valueOf(change).multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(base), 2, java.math.RoundingMode.HALF_UP); }
    private record ProductStat(Long productId, String productName, int quantity, BigDecimal salesAmount) { }
}

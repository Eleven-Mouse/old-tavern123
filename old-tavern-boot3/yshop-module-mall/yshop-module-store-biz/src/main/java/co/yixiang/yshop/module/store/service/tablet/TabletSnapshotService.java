package co.yixiang.yshop.module.store.service.tablet;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.store.dal.mysql.tablet.TabletReadMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TabletSnapshotService {
    private final TabletDeviceService devices;
    private final TabletReadMapper read;
    private final ObjectMapper json;
    @Value("${yshop.tablet.timeout-minutes:15}") private int timeoutMinutes;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TabletSnapshot snapshot(String token) {
        var device = devices.authenticate(token);
        return snapshot(device.getShopId());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TabletSnapshot snapshotForShop(Long shopId) {
        return snapshot(shopId);
    }

    private TabletSnapshot snapshot(Long shopId) {
        TabletSnapshot snapshot = new TabletSnapshot();
        snapshot.setShopId(shopId);
        snapshot.setGeneratedAt(System.currentTimeMillis());
        snapshot.setTimeoutMinutes(Math.max(1, timeoutMinutes));
        snapshot.setTables(read.tables(shopId));
        var tables = snapshot.getTables().stream().collect(Collectors.toMap(TabletSnapshot.Table::getId, Function.identity()));
        Map<Long, TabletSnapshot.Order> orders = read.orders(shopId).stream()
                .filter(o -> tables.containsKey(o.getTableId()))
                .collect(Collectors.toMap(TabletSnapshot.Order::getId, Function.identity(), (a, b) -> a, java.util.LinkedHashMap::new));
        LocalDateTime now = LocalDateTime.now();
        orders.values().forEach(o -> {
            o.setMark(mask(o.getMark()));
            o.setTimeout(isTimeout(o.getOrderState(), o.getCreateTime(), now, timeoutMinutes));
            tables.get(o.getTableId()).getOrders().add(o);
        });
        read.items(shopId).forEach(i -> {
            if (!orders.containsKey(i.getOrderId())) return;
            i.setIngredientImages(images(i.getIngredientPics()));
            i.setProcessImages(images(i.getMakePics()));
            i.setRemark(remark(i.getCartInfo()));
            orders.get(i.getOrderId()).getItems().add(i);
        });
        read.vouchers(shopId).forEach(v -> { if (orders.containsKey(v.getOrderId())) orders.get(v.getOrderId()).getVouchers().add(v); });
        read.gifts(shopId).forEach(g -> {
            long days = ChronoUnit.DAYS.between(now.toLocalDate(), g.getExpireTime().toLocalDate());
            if (orders.containsKey(g.getOrderId()) && g.getExpireTime().isAfter(now) && days >= 0 && days <= 7) {
                g.setDays(days); orders.get(g.getOrderId()).getGifts().add(g);
            }
        });
        read.coupons(shopId).forEach(coupon -> {
            long days = ChronoUnit.DAYS.between(now.toLocalDate(), coupon.getExpireTime().toLocalDate());
            if (orders.containsKey(coupon.getOrderId()) && coupon.getExpireTime().isAfter(now) && days >= 0 && days <= 7) {
                coupon.setDays(days); orders.get(coupon.getOrderId()).getCoupons().add(coupon);
            }
        });
        try { snapshot.setRevision(TabletDeviceService.hash(json.writeValueAsString(snapshot.getTables()))); }
        catch (Exception e) { throw new IllegalStateException("平板快照序列化失败", e); }
        return snapshot;
    }

    public TabletSnapshot.Table detail(String token, Long tableId) {
        return snapshot(token).getTables().stream().filter(t -> t.getId().equals(tableId)).findFirst()
                .orElseThrow(() -> new ServiceException(404, "桌台不存在或不属于本设备门店"));
    }

    static boolean isTimeout(int state, LocalDateTime created, LocalDateTime now, int minutes) {
        return (state == 20 || state == 30) && created != null && !created.plusMinutes(Math.max(1, minutes)).isAfter(now);
    }

    static String mask(String text) {
        return text == null ? "" : text.replaceAll("\\d{7,}", "***");
    }

    List<String> images(String value) {
        if (value == null || value.isBlank()) return List.of();
        try {
            List<String> values = value.trim().startsWith("[")
                    ? json.readValue(value, json.getTypeFactory().constructCollectionType(List.class, String.class))
                    : Arrays.asList(value.split(","));
            return values.stream().filter(v -> v != null && !v.isBlank()).map(String::trim)
                    .filter(v -> v.startsWith("https://") || v.startsWith("http://") || (v.startsWith("/") && !v.startsWith("//")))
                    .toList();
        } catch (Exception e) { return List.of(); }
    }

    String remark(String value) {
        if (value == null || value.isBlank()) return "";
        if (!value.trim().startsWith("{")) return value.trim().startsWith("[") ? "" : mask(value);
        try {
            var node = json.readTree(value);
            return mask(node.path("remark").asText(node.path("mark").asText("")));
        } catch (Exception e) { return ""; }
    }
}

package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.service.storeorder.AppStoreOrderService;
import co.yixiang.yshop.module.member.api.user.MemberUserApi;
import co.yixiang.yshop.module.product.api.stock.OfflineOrderStockApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.store.service.table.AppTableService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

@Service
@RequiredArgsConstructor
public class StaffOfflineOrderService {
    private final StaffOfflineRequestMapper requests;
    private final StaffOfflineRegistry registry;
    private final AppTableService sessions;
    private final TableRuntimeApi tables;
    private final StoreOrderMapper orders;
    private final StoreOrderCartInfoMapper items;
    private final AppStoreOrderService ordering;
    private final MemberUserApi members;
    private final OfflineOrderStockApi stock;
    private final ObjectMapper json;
    @jakarta.annotation.Resource private DineBatchService batchOrders;

    @Data public static class Submission {
        @NotBlank @Pattern(regexp = "[A-Za-z0-9-]{16,64}") private String requestId;
        @NotNull private Long staffId;
        @NotNull private Long memberId;
        @NotBlank private String sessionToken;
        @NotNull @DecimalMin("0.00") private BigDecimal expectedTotal;
        @NotEmpty private List<@NotNull @DecimalMin("0.00") BigDecimal> expectedPrices;
        private Long targetOrderId;
        @NotNull @Valid private AppOrderParam order;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> context(Long staffId, Long tableId) {
        tables.lockTables(List.of(tableId));
        String token = sessions.createStaffSession(tableId);
        return Map.of("staffId", staffId, "sessionToken", token);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> submit(Long staffId, Submission req) {
        return submit(staffId, req, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> submitV2(Long staffId, Submission req) {
        return submit(staffId, req, true);
    }

    private Map<String, Object> submit(Long staffId, Submission req, boolean v2) {
        if (!Objects.equals(staffId, req.staffId)) throw fail("原员工身份不一致，停止补交");
        String id = key(staffId, req.requestId), digest = hash(req);
        registry.remember(id, staffId, digest);
        var entry = requests.lock(id);
        if (!Objects.equals(entry.getStaffId(), staffId)) throw fail("请求归属不一致");
        if ("CANCELLED".equals(entry.getStatus())) throw fail("原请求已取消，不能重放");
        if (entry.getDigest() != null && !entry.getDigest().equals(digest)) throw fail("同一请求编号的内容不一致");
        if ("DELIVERED".equals(entry.getStatus())) return result(entry);
        AppOrderParam order = json.convertValue(req.order, AppOrderParam.class);
        validateItems(order);
        if (req.expectedPrices.size() != order.getProductId().size()) throw fail("商品价格快照不完整");
        tables.lockTableGroup(order.getTableId());
        tables.validateAccess(order.getTableId(), req.sessionToken);
        Long primaryTableId = tables.resolvePrimaryTableId(order.getTableId());
        if (primaryTableId == null) primaryTableId = order.getTableId();
        if (req.memberId < 0) throw fail("会员身份不合法");
        if (req.memberId > 0) {
            var member = members.getUser(req.memberId);
            if (member == null || !Integer.valueOf(0).equals(member.getStatus())) throw fail("原会员已失效，请处理待提交请求");
        }
        if (req.targetOrderId != null) {
            StoreOrderDO target = orders.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                    .eq(StoreOrderDO::getId, req.targetOrderId).last("FOR UPDATE"));
            if (target == null || !Objects.equals(target.getTableId(), primaryTableId)
                    || (!v2 && !Objects.equals(target.getUid(), req.memberId)) || !Integer.valueOf(0).equals(target.getPaid())
                    || target.getOrderState() == null || target.getOrderState() < 10 || target.getOrderState() >= 60)
                throw fail("原加单订单、会员或结账状态已变化，请人工处理");
        }
        List<OfflineOrderStockApi.Selection> selections = new ArrayList<>();
        for (int i = 0; i < order.getProductId().size(); i++) selections.add(new OfflineOrderStockApi.Selection(
                Long.valueOf(order.getProductId().get(i)), order.getSpec().get(i), Integer.parseInt(order.getNumber().get(i)), req.expectedPrices.get(i)));
        var inventory = stock.lockAndValidate(selections);
        order.setRequestId(id); order.setTableSessionToken(req.sessionToken);
        order.setOrderType("desk"); order.setPayType("offline"); order.setCouponId(null); order.setMobile(null);
        Map<String, Object> created = v2 ? batchOrders.submit(req.memberId, staffId, "staff", order, req.targetOrderId) : req.targetOrderId == null
                ? ordering.createDineOrder(req.memberId, order) : ordering.addItems(req.memberId, order);
        String orderNo = String.valueOf(created.get("orderId"));
        StoreOrderDO stored = orders.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getOrderId, orderNo).last("FOR UPDATE"));
        if (stored == null || (!v2 && !Objects.equals(stored.getUid(), req.memberId))
                || !Objects.equals(stored.getTableId(), primaryTableId)) throw fail("订单归属校验失败");
        // 服务端重算后比对；不一致则整笔订单和库存事务回滚，不能静默按新价成交。
        if (!v2 && stored.getTotalPrice().compareTo(req.expectedTotal) != 0) throw fail("商品金额已变化，未下单，请重新确认");
        var lines = items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>()
                .eq(StoreOrderCartInfoDO::getOid, stored.getId())
                .eq(v2, StoreOrderCartInfoDO::getBatchId, created.get("batchId")).orderByAsc(StoreOrderCartInfoDO::getId));
        if (v2 && lines.stream().map(x -> x.getPrice().multiply(BigDecimal.valueOf(x.getNumber()))).reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(req.expectedTotal) != 0) throw fail("本次批次商品金额已变化");
        if (lines.size() != req.expectedPrices.size()) throw fail("商品明细已变化，请重新确认");
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).getPrice().compareTo(req.expectedPrices.get(i)) != 0) throw fail("规格价格已变化，请重新确认");
        }
        stock.requireConsumed(inventory);
        if (!v2) orders.updateById(StoreOrderDO.builder().id(stored.getId()).serverId(staffId).build());
        sessions.attachSessionOrder(req.sessionToken, order.getTableId());
        requests.delivered(id, digest, orderNo);
        return Map.of("status", "DELIVERED", "orderId", orderNo);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> status(Long staffId, String requestId, boolean cancel) {
        String id = key(staffId, requestId);
        // 查询也占位并获取同一唯一键锁，等待正在提交的原事务落定。
        requests.reserve(id, staffId);
        var entry = requests.lock(id);
        if (!Objects.equals(staffId, entry.getStaffId())) throw fail("请求归属不一致");
        if (cancel && "RESERVED".equals(entry.getStatus())) { requests.cancel(id); entry.setStatus("CANCELLED"); }
        return result(entry);
    }

    private Map<String, Object> result(StaffOfflineRequestMapper.Entry entry) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", entry.getStatus()); result.put("orderId", entry.getOrderNo()); return result;
    }
    private void validateItems(AppOrderParam order) {
        if (order.getTableId() == null || order.getShopId() == null || order.getProductId() == null
                || order.getProductId().isEmpty() || order.getProductId().size() > 100 || order.getNumber() == null || order.getSpec() == null
                || order.getProductId().size() != order.getNumber().size() || order.getProductId().size() != order.getSpec().size())
            throw fail("商品规格参数不完整");
        for (int i = 0; i < order.getProductId().size(); i++) {
            try { if (Long.parseLong(order.getProductId().get(i)) <= 0 || Integer.parseInt(order.getNumber().get(i)) <= 0
                    || Integer.parseInt(order.getNumber().get(i)) > 1000 || order.getSpec().get(i) == null || order.getSpec().get(i).isBlank()) throw fail("商品数量或规格不合法"); }
            catch (NumberFormatException e) { throw fail("商品数量不合法"); }
        }
    }
    static String key(Long staffId, String requestId) { return "sf-" + sha(staffId + ":" + requestId).substring(0, 60); }
    private String hash(Submission req) {
        try { return sha(json.writeValueAsString(json.valueToTree(req))); }
        catch (Exception e) { throw fail("无法核对请求内容"); }
    }
    private static String sha(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
    private ServiceException fail(String text) { return new ServiceException(409, text); }
}

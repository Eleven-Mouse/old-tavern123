package co.yixiang.yshop.module.order.service.accounting;

import cn.hutool.crypto.digest.DigestUtil;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.util.json.JsonUtils;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.ProductionReviewController.Correction;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.ProductionReviewController.BatchCorrection;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.*;
import co.yixiang.yshop.module.order.dal.mysql.accounting.*;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.dal.mysql.workpayroll.PayrollStatementMapper;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ProductionReviewService {
    private final DineReportingMapper reporting;
    private final DineProductionEventMapper events;
    private final ProductionCorrectionMapper corrections;
    private final StoreOrderMapper orders;
    private final StoreOrderCartInfoMapper items;
    private final PayrollStatementMapper payroll;
    private final StaffShopScope scope;
    private final AdminUserApi users;
    private static final BusinessDayRule RULE = new BusinessDayRule("06:00");

    public record Row(DineProductionEventDO event, String employeeName, String orderNo, String title,
            List<String> issues, String sourceVersion, String completedTime, String businessDate,
            String correctedBusinessDate, String correctionTime, ProductionCorrectionDO correction) {}

    @Transactional(readOnly = true)
    public List<Row> list(ReportQueryVO query, Long makerId) {
        return listRecords(query, makerId, false);
    }

    @Transactional(readOnly = true)
    public List<Row> details(ReportQueryVO query, Long makerId) {
        return listRecords(query, makerId, true);
    }

    private List<Row> listRecords(ReportQueryVO query, Long makerId, boolean all) {
        if (query.getProductId()!=null || query.getCategoryId()!=null || query.getTableId()!=null || query.getServerId()!=null)
            throw error("出品核对仅支持营业日和制作员工筛选");
        Long shop = scope.resolve(query.getShopId());
        var range = DineSalesReportService.range(query, RULE);
        var output = reporting.output(shop, range[0], range[1]).stream().filter(e -> makerId.equals(e.getMakerId())).toList();
        if (output.isEmpty()) return List.of();
        var history = new HashMap<Long, ProductionCorrectionDO>();
        corrections.selectList(new LambdaQueryWrapper<ProductionCorrectionDO>().eq(ProductionCorrectionDO::getShopId, shop)
                .in(ProductionCorrectionDO::getEventId, output.stream().map(DineProductionEventDO::getId).toList()))
                .forEach(c -> history.put(c.getEventId(), c));
        var orderIds = output.stream().map(DineProductionEventDO::getOrderId).filter(Objects::nonNull).distinct().toList();
        var orderMap = orderIds.isEmpty() ? Map.<Long, co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO>of()
                : orders.selectBatchIds(orderIds).stream().collect(java.util.stream.Collectors.toMap(o -> o.getId(), o -> o));
        var itemIds = output.stream().map(DineProductionEventDO::getItemId).filter(Objects::nonNull).distinct().toList();
        var itemMap = itemIds.isEmpty() ? Map.<Long, co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO>of()
                : items.selectBatchIds(itemIds).stream().collect(java.util.stream.Collectors.toMap(i -> i.getId(), i -> i));
        var user = users.getUser(makerId);
        return output.stream().filter(e -> all || !issues(e).isEmpty() || history.containsKey(e.getId())).map(e -> {
            var item = e.getItemId() == null ? null : itemMap.get(e.getItemId());
            var order = e.getOrderId() == null ? null : orderMap.get(e.getOrderId());
            String title = item != null && Objects.equals(item.getOid(), e.getOrderId()) && Objects.equals(item.getProductId(), e.getProductId())
                    ? item.getTitle() : "商品#" + e.getProductId();
            var correction = history.get(e.getId());
            return new Row(e, user == null ? "员工" + makerId : user.getNickname(), order == null ? null : order.getOrderId(), title,
                    issues(e), version(e), e.getCompletedTime().toString().replace('T', ' '), e.getBusinessDate().toString(),
                    RULE.dateOf(e.getCompletedTime()).toString(), correction == null || correction.getCreateTime() == null ? null
                    : correction.getCreateTime().toString().replace('T', ' '), correction);
        }).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void correct(Long eventId, Correction req) {
        correctRecord(eventId, req, true);
    }

    @Transactional(rollbackFor = Exception.class)
    public void batchCorrect(BatchCorrection req) {
        if (req.items().stream().map(item -> item.eventId()).distinct().count() != req.items().size())
            throw error("不能重复选择同一条出品记录");
        for (var item : req.items().stream().sorted(Comparator.comparing(item -> item.eventId())).toList()) {
            correctRecord(item.eventId(), new Correction(item.requestId(), item.sourceVersion(), req.unitName(), req.reason()), true);
        }
    }

    private void correctRecord(Long eventId, Correction req, boolean allowOwn) {
        Long shop = scope.resolve(null), operator = SecurityFrameworkUtils.getLoginUserId();
        // 与工资生成、审核共用锁；先锁策略再锁事件，避免审核期间来源被改到一半。
        payroll.lockPolicy(shop);
        var event = events.selectOne(new LambdaQueryWrapper<DineProductionEventDO>()
                .eq(DineProductionEventDO::getId, eventId).eq(DineProductionEventDO::getShopId, shop).last("FOR UPDATE"));
        if (event == null) throw new ServiceException(404, "出品记录不存在");
        if (!allowOwn && operator.equals(event.getMakerId())) throw new ServiceException(403, "不能更正本人的出品记录，请由其他管理员核对");
        String unit = req.unitName().trim(), reason = req.reason().trim();
        if (unit.isBlank() || reason.isBlank()) throw error("请填写实际单位和核对依据");
        var old = corrections.selectOne(ProductionCorrectionDO::getEventId, eventId);
        if (old != null) {
            var after = JsonUtils.parseObject(old.getAfterData(), DineProductionEventDO.class);
            if (req.requestId().equals(old.getRequestId()) && req.sourceVersion().equals(old.getSourceVersion())
                    && operator.equals(old.getOperatorId()) && unit.equals(after.getUnitName()) && reason.equals(old.getReason())) return;
            throw error("该出品已由管理员更正，请刷新核对记录");
        }
        if (corrections.selectOne(ProductionCorrectionDO::getRequestId, req.requestId()) != null) throw error("请求编号已用于其他更正");
        if (!req.sourceVersion().equals(version(event))) throw error("出品来源已变化，请刷新后重新核对");
        if (issues(event).isEmpty()) throw error("该记录没有待核对异常，不能通过此入口改写");
        if (event.getUnitName()!=null && !event.getUnitName().isBlank() && !event.getUnitName().equals(unit))
            throw error("已有明确单位不能通过补缺核对改为其他单位");
        if (event.getCompletedTime()==null || event.getCompletedTime().isAfter(java.time.LocalDateTime.now()))
            throw error("真实出品时间异常，请先核对原始记录");
        String before = JsonUtils.toJsonString(event);
        var businessDate = RULE.dateOf(event.getCompletedTime());
        int changed = events.update(null, new LambdaUpdateWrapper<DineProductionEventDO>()
                .eq(DineProductionEventDO::getId, eventId).eq(DineProductionEventDO::getShopId, shop)
                .set(DineProductionEventDO::getUnitName, unit).set(DineProductionEventDO::getDayStart, "06:00")
                .set(DineProductionEventDO::getBusinessDate, businessDate));
        if (changed != 1) throw error("出品来源已变化，请刷新");
        var audit = new ProductionCorrectionDO(); audit.setEventId(eventId); audit.setShopId(shop); audit.setOperatorId(operator);
        audit.setRequestId(req.requestId()); audit.setSourceVersion(req.sourceVersion()); audit.setReason(reason);
        audit.setBeforeData(before); audit.setAfterData(JsonUtils.toJsonString(events.selectById(eventId))); corrections.insert(audit);
    }

    private static List<String> issues(DineProductionEventDO event) {
        var result = new ArrayList<String>();
        if (event.getUnitName()==null || event.getUnitName().isBlank()) result.add("出品单位缺失");
        if (!"06:00".equals(event.getDayStart())) result.add("营业日分界不是06:00");
        return result;
    }

    private static String version(DineProductionEventDO event) {
        return DigestUtil.sha256Hex(JsonUtils.toJsonString(event));
    }
    private static ServiceException error(String message) { return new ServiceException(409, message); }
}

package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.StaffMemberOrderReqVO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.StaffBindMemberReqVO;
import co.yixiang.yshop.module.member.api.benefit.MemberLevelBenefitApi;
import co.yixiang.yshop.module.member.api.benefit.MemberPromotionGiftApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import co.yixiang.yshop.module.member.api.user.MemberUserApi;
import co.yixiang.yshop.framework.common.enums.CommonStatusEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.storeorder.AppStoreOrderService;
import co.yixiang.yshop.module.store.service.table.AppTableService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Objects;
import java.math.BigDecimal;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

/** 服务员代客创建堂食订单，复用顾客下单的库存、价格和幂等逻辑。 */
@Service
public class StaffDineOrderService {

    private static final long ANONYMOUS_USER_ID = 0L;

    @Resource private AppStoreOrderService appStoreOrderService;
    @Resource private AppTableService appTableService;
    @Resource private StoreOrderMapper storeOrderMapper;
    @Resource private MemberUserApi memberUserApi;
    @Resource private MemberLevelBenefitApi memberLevelBenefitApi;
    @Resource private MemberPromotionGiftApi memberPromotionGiftApi;
    @Resource private TableRuntimeApi tableRuntimeApi;
    @Resource private StoreOrderStatusService orderStatusService;
    @Resource private DineOrderService dineOrderService;

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> bindMember(Long orderId, Long staffId, StaffBindMemberReqVO req) {
        // 锁前仅定位桌台，避免完整订单快照进入会话缓存，影响并发重试的结算预览。
        StoreOrderDO order = storeOrderMapper.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .select(StoreOrderDO::getTableId, StoreOrderDO::getDineType).eq(StoreOrderDO::getId, orderId));
        if (order == null || !Integer.valueOf(1).equals(order.getDineType()) || order.getTableId() == null) {
            throw new ServiceException(400, "堂食订单不存在");
        }
        tableRuntimeApi.lockTables(List.of(order.getTableId()));
        order = storeOrderMapper.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getId, orderId).last("FOR UPDATE"));
        if (order == null) throw new ServiceException(409, "订单已变化，请刷新后重试");
        if (DineBatchService.enabled(order)) throw new ServiceException(409, "请在点单时绑定本次批次会员，不能把整桌消费绑定给一个会员");
        if (Objects.equals(order.getUid(), req.getMemberId())) return dineOrderService.settlementPreview(orderId);
        if (order.getUid() != null && order.getUid() > 0) throw new ServiceException(409, "订单已绑定会员，不可更换");
        if (order.getOrderState() == null || order.getOrderState() < 10 || order.getOrderState() >= 60
                || !Integer.valueOf(0).equals(order.getPaid()) || !Objects.equals(order.getStateVersion(), req.getExpectedVersion())) {
            throw new ServiceException(409, "订单状态已变化或已进入结账，请刷新后重试");
        }
        var member = memberUserApi.getUser(req.getMemberId());
        if (member == null || !CommonStatusEnum.ENABLE.getStatus().equals(member.getStatus())) {
            throw new ServiceException(400, "会员不存在或已停用，请重新识别会员");
        }
        BigDecimal discount = DinePayableAmount.memberDiscount(order.getTotalPrice(), memberLevelBenefitApi.getDiscount(member.getId()));
        order.setDeductionPrice(discount);
        BigDecimal gift = memberPromotionGiftApi.consumeForOrder(member.getId(), orderId, DinePayableAmount.of(order));
        BigDecimal totalGift = (order.getGiftAmount() == null ? BigDecimal.ZERO : order.getGiftAmount()).add(gift);
        int changed = storeOrderMapper.update(null, new LambdaUpdateWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getId, orderId).eq(StoreOrderDO::getStateVersion, req.getExpectedVersion())
                .eq(StoreOrderDO::getPaid, 0).between(StoreOrderDO::getOrderState, 10, 50)
                .set(StoreOrderDO::getUid, member.getId()).set(StoreOrderDO::getDeductionPrice, discount)
                .set(StoreOrderDO::getGiftAmount, totalGift)
                .set(StoreOrderDO::getPayPrice, order.getTotalPrice().subtract(discount)
                        .subtract(order.getCouponPrice() == null ? BigDecimal.ZERO : order.getCouponPrice()).max(BigDecimal.ZERO))
                .set(StoreOrderDO::getStateVersion, req.getExpectedVersion() + 1));
        if (changed != 1) throw new ServiceException(409, "订单已变化，请刷新后重试");
        orderStatusService.create(staffId, orderId, "BIND_MEMBER", "requestId=" + req.getRequestId(), "绑定会员并应用权益");
        dineOrderService.publishOrderSync(orderId);
        return dineOrderService.settlementPreview(orderId);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createWithMember(Long staffId, StaffMemberOrderReqVO param, boolean addItems) {
        var member = memberUserApi.getUser(param.getMemberId());
        if (member == null || !CommonStatusEnum.ENABLE.getStatus().equals(member.getStatus())) {
            throw new ServiceException(400, "会员不存在或已停用，请重新识别会员");
        }
        return create(staffId, param, addItems, member.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> submit(Long staffId, AppOrderParam param) {
        return create(staffId, param, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> addItems(Long staffId, AppOrderParam param) {
        return create(staffId, param, true);
    }

    public Map<String, Object> summary(Long staffId) {
        LocalDateTime start = LocalDate.now().atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        LambdaQueryWrapper<StoreOrderDO> base = new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getServerId, staffId).eq(StoreOrderDO::getDineType, 1)
                .ge(StoreOrderDO::getCreateTime, start).lt(StoreOrderDO::getCreateTime, end);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("todayOrderCount", storeOrderMapper.selectCount(base));
        result.put("pendingOrderCount", storeOrderMapper.selectCount(base.clone()
                .in(StoreOrderDO::getOrderState, 10, 20, 30, 40, 50, 60)));
        result.put("settledOrderCount", storeOrderMapper.selectCount(base.clone()
                .eq(StoreOrderDO::getOrderState, 70)));
        return result;
    }

    private Map<String, Object> create(Long staffId, AppOrderParam param, boolean addItems) {
        return create(staffId, param, addItems, ANONYMOUS_USER_ID);
    }

    private Map<String, Object> create(Long staffId, AppOrderParam param, boolean addItems, Long memberId) {
        param.setOrderType("desk");
        param.setPayType("offline");
        param.setCouponId(null);
        param.setMobile(null);
        String sessionToken = appTableService.createStaffSession(param.getTableId());
        param.setTableSessionToken(sessionToken);
        Map<String, Object> result = addItems
                ? appStoreOrderService.addItems(memberId, param)
                : appStoreOrderService.createDineOrder(memberId, param);
        String orderNo = String.valueOf(result.get("orderId"));
        StoreOrderDO order = storeOrderMapper.selectOne(new LambdaQueryWrapper<StoreOrderDO>()
                .eq(StoreOrderDO::getOrderId, orderNo).last("FOR UPDATE"));
        if (order == null || !memberId.equals(order.getUid()) || !param.getTableId().equals(order.getTableId())) {
            throw new ServiceException(409, "请求已用于其他会员或桌台，请刷新后重试");
        }
        if (order.getServerId() != null && !staffId.equals(order.getServerId())) {
            throw new ServiceException(409, "该请求已由其他员工处理，请刷新后重试");
        }
        if (order.getServerId() == null) {
            storeOrderMapper.updateById(StoreOrderDO.builder().id(order.getId()).serverId(staffId).build());
        }
        appTableService.attachSessionOrder(sessionToken, param.getTableId());
        return result;
    }
}

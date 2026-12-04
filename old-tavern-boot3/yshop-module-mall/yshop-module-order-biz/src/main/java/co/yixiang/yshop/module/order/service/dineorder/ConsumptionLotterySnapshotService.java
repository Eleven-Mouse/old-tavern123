package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.dal.dataobject.storeorder.ConsumptionLotteryEntryDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.ConsumptionLotteryOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.DineOrderBatchDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.ConsumptionLotteryEntryMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.ConsumptionLotteryOrderMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** 须由收款事务在锁定订单后调用；不推断旧订单身份。 */
@Service
@RequiredArgsConstructor
public class ConsumptionLotterySnapshotService {
    private final ConsumptionLotteryOrderMapper snapshots;
    private final ConsumptionLotteryEntryMapper entries;

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void capture(Long orderId, BigDecimal received, LocalDateTime confirmedAt,
                        List<DineOrderBatchDO> batches, List<StoreOrderCartInfoDO> items) {
        if (orderId == null || received == null || received.signum() < 0 || confirmedAt == null
                || batches == null || items == null) throw new IllegalArgumentException("抽奖到账快照参数无效");
        confirmedAt = confirmedAt.withNano(0);
        var previous = snapshots.selectOne(new LambdaQueryWrapper<ConsumptionLotteryOrderDO>()
                .eq(ConsumptionLotteryOrderDO::getOrderId, orderId).last("FOR UPDATE"));
        if (previous != null) {
            if (previous.getReceivedAmount().compareTo(received) != 0 || !Objects.equals(previous.getConfirmedAt(), confirmedAt))
                throw new IllegalStateException("重复确认的抽奖到账快照不一致");
            return;
        }
        var knownIds = batches.stream().map(DineOrderBatchDO::getId).filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        if (batches.stream().anyMatch(b -> !Objects.equals(orderId, b.getOrderId()) || b.getId() == null)
                || items.stream().anyMatch(i -> !Objects.equals(orderId, i.getOid())
                || (i.getNumber() != null && i.getNumber() > 0 && !knownIds.contains(i.getBatchId()))))
            throw new IllegalStateException("订单明细缺少可靠的顾客批次关联");
        Set<Long> members = ConsumptionLotteryRules.eligibleMembers(
                batches.stream().map(b -> new ConsumptionLotteryRules.Batch(b.getId(), b.getMemberId(), b.getState())).toList(),
                items.stream().map(i -> new ConsumptionLotteryRules.Item(i.getBatchId(), i.getNumber())).toList());
        var snapshot = new ConsumptionLotteryOrderDO();
        snapshot.setOrderId(orderId); snapshot.setReceivedAmount(received); snapshot.setCustomerCount(members.size());
        snapshot.setThresholdAmount(ConsumptionLotteryRules.threshold(members.size()));
        snapshot.setConfirmedAt(confirmedAt); snapshot.setDeadlineAt(confirmedAt.plusMinutes(10));
        if (snapshots.insert(snapshot) != 1 || snapshot.getId() == null) throw new IllegalStateException("抽奖到账快照保存失败");
        boolean qualified = ConsumptionLotteryRules.meetsThreshold(received, members.size());
        for (Long member : members.stream().sorted().toList()) {
            var entry = new ConsumptionLotteryEntryDO(); entry.setLotteryOrderId(snapshot.getId()); entry.setOrderId(orderId);
            entry.setMemberId(member); entry.setQualified(qualified ? 1 : 0); entry.setGrantStatus("NONE");
            if (entries.insert(entry) != 1) throw new IllegalStateException("抽奖顾客快照保存失败");
        }
    }
}

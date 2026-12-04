package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.ConsumptionLotteryEntryDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.ConsumptionLotteryOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.ConsumptionLotteryEntryMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.ConsumptionLotteryOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Objects;

/** 独立事务先提交中奖结果，不能与后续权益发放合并。 */
@Service
@RequiredArgsConstructor
public class ConsumptionLotteryDrawStateService {
    private final ConsumptionLotteryEntryMapper entries;
    private final ConsumptionLotteryOrderMapper snapshots;
    private final StoreOrderMapper orders;

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public ConsumptionLotteryEntryDO draw(Long entryId, Long memberId) {
        if (entryId == null || memberId == null || memberId <= 0) throw invalid();
        var entry = entries.selectOne(new LambdaQueryWrapper<ConsumptionLotteryEntryDO>()
                .eq(ConsumptionLotteryEntryDO::getId, entryId).last("FOR UPDATE"));
        if (entry == null || !Objects.equals(entry.getMemberId(), memberId)) throw invalid();
        ConsumptionLotteryOrderDO snapshot = snapshots.selectById(entry.getLotteryOrderId());
        var order = orders.selectById(entry.getOrderId());
        if (snapshot == null || order == null || !Objects.equals(snapshot.getOrderId(), entry.getOrderId())
                || !Integer.valueOf(1).equals(order.getPaid()) || !Integer.valueOf(1).equals(entry.getQualified())
                || snapshot.getReceivedAmount() == null || snapshot.getThresholdAmount() == null
                || snapshot.getCustomerCount() == null || order.getPayableAmount() == null
                || snapshot.getReceivedAmount().compareTo(order.getPayableAmount()) != 0
                || snapshot.getThresholdAmount().compareTo(ConsumptionLotteryRules.threshold(snapshot.getCustomerCount())) != 0
                || !ConsumptionLotteryRules.meetsThreshold(snapshot.getReceivedAmount(), snapshot.getCustomerCount())) throw invalid();
        if (entry.getPrizeAmount() != null) return entry;
        LocalDateTime now = LocalDateTime.now();
        if (snapshot.getConfirmedAt() == null || snapshot.getDeadlineAt() == null
                || !snapshot.getDeadlineAt().equals(snapshot.getConfirmedAt().plusMinutes(10))
                || now.isBefore(snapshot.getConfirmedAt()) || !now.isBefore(snapshot.getDeadlineAt())) throw invalid();
        entry.setPrizeAmount(ConsumptionLotteryRules.draw()); entry.setDrawnAt(now); entry.setGrantStatus("PENDING");
        if (entries.updateById(entry) != 1) throw new IllegalStateException("中奖结果保存失败");
        return entry;
    }

    private ServiceException invalid() { return new ServiceException(409, "抽奖资格无效或已过期"); }
}

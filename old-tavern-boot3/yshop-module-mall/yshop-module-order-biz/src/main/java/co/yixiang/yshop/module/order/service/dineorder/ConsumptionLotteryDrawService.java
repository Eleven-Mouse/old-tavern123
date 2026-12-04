package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.member.api.benefit.MemberLotteryGiftApi;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.ConsumptionLotteryEntryDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.ConsumptionLotteryEntryMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 中奖结果已提交后才发放权益；失败保留结果并可重新尝试。 */
@Service
@RequiredArgsConstructor
public class ConsumptionLotteryDrawService {
    private final ConsumptionLotteryDrawStateService state;
    private final ConsumptionLotteryEntryMapper entries;
    private final MemberLotteryGiftApi gifts;

    public ConsumptionLotteryEntryDO draw(Long entryId, Long memberId) {
        var entry = state.draw(entryId, memberId);
        if ("DONE".equals(entry.getGrantStatus())) return entry;
        try {
            var grant = gifts.grant(entry.getId(), entry.getOrderId(), entry.getMemberId(), entry.getPrizeAmount());
            entries.update(null, new LambdaUpdateWrapper<ConsumptionLotteryEntryDO>()
                    .eq(ConsumptionLotteryEntryDO::getId, entry.getId()).eq(ConsumptionLotteryEntryDO::getGrantStatus, "PENDING")
                    .set(ConsumptionLotteryEntryDO::getGrantStatus, "DONE").set(ConsumptionLotteryEntryDO::getGiftId, grant.giftId())
                    .set(ConsumptionLotteryEntryDO::getGrantLogId, grant.logId()).set(ConsumptionLotteryEntryDO::getGrantError, null));
        } catch (RuntimeException error) {
            String reason = error.getClass().getSimpleName() + ": " + String.valueOf(error.getMessage());
            if (reason.length() > 500) reason = reason.substring(0, 500);
            entries.update(null, new LambdaUpdateWrapper<ConsumptionLotteryEntryDO>()
                    .eq(ConsumptionLotteryEntryDO::getId, entry.getId()).eq(ConsumptionLotteryEntryDO::getGrantStatus, "PENDING")
                    .set(ConsumptionLotteryEntryDO::getGrantError, reason));
        }
        return entries.selectById(entry.getId());
    }
}

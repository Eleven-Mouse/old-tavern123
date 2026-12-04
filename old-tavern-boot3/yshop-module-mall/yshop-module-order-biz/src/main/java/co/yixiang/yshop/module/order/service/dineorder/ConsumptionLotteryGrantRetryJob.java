package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.dal.dataobject.storeorder.ConsumptionLotteryEntryDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.ConsumptionLotteryEntryMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 已保存的中奖结果定期重试发放；同一奖励的幂等性由权益来源唯一键保证。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ConsumptionLotteryGrantRetryJob {
    private final ConsumptionLotteryEntryMapper entries;
    private final ConsumptionLotteryDrawService draws;
    private long cursor;

    @Scheduled(initialDelay = 60000, fixedDelay = 60000)
    public synchronized void retry() {
        var batch = entries.selectList(new LambdaQueryWrapper<ConsumptionLotteryEntryDO>()
                .eq(ConsumptionLotteryEntryDO::getGrantStatus, "PENDING")
                .gt(ConsumptionLotteryEntryDO::getId, cursor).orderByAsc(ConsumptionLotteryEntryDO::getId).last("LIMIT 100"));
        if (batch.isEmpty()) { cursor = 0; return; }
        for (var entry : batch) {
            cursor = entry.getId();
            try { draws.draw(entry.getId(), entry.getMemberId()); }
            catch (RuntimeException error) { log.warn("抽奖奖励重试失败，记录编号：{}，错误类型：{}", entry.getId(), error.getClass().getSimpleName()); }
        }
    }
}

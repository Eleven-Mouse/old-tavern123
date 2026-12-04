package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.dal.dataobject.storeorder.ConsumptionLotteryEntryDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.ConsumptionLotteryEntryMapper;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ConsumptionLotteryGrantRetryJobTest {
    @Test void failureInOneEntryDoesNotPreventOthers() {
        var entries = mock(ConsumptionLotteryEntryMapper.class);
        var draws = mock(ConsumptionLotteryDrawService.class);
        var first = new ConsumptionLotteryEntryDO(); first.setId(1L); first.setMemberId(10L);
        var second = new ConsumptionLotteryEntryDO(); second.setId(2L); second.setMemberId(20L);
        when(entries.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(first, second));
        when(draws.draw(1L, 10L)).thenThrow(new IllegalStateException("失败"));
        new ConsumptionLotteryGrantRetryJob(entries, draws).retry();
        verify(draws).draw(1L, 10L); verify(draws).draw(2L, 20L);
    }
}

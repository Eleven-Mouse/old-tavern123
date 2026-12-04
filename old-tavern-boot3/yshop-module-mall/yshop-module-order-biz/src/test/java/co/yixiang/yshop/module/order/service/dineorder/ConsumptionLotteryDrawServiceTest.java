package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.member.api.benefit.MemberLotteryGiftApi;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.ConsumptionLotteryEntryDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.ConsumptionLotteryEntryMapper;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ConsumptionLotteryDrawServiceTest {
    @org.junit.jupiter.api.BeforeAll static void initializeMapping() {
        var configuration = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        var assistant = new org.apache.ibatis.builder.MapperBuilderAssistant(configuration, "lottery-test");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, ConsumptionLotteryEntryDO.class);
    }
    private final ConsumptionLotteryDrawStateService state = mock(ConsumptionLotteryDrawStateService.class);
    private final ConsumptionLotteryEntryMapper entries = mock(ConsumptionLotteryEntryMapper.class);
    private final MemberLotteryGiftApi gifts = mock(MemberLotteryGiftApi.class);
    private final ConsumptionLotteryDrawService service = new ConsumptionLotteryDrawService(state, entries, gifts);

    @Test void savesResultBeforeGrantAndRecordsGrantIdentifiers() {
        var entry = pending();
        when(state.draw(1L, 3L)).thenReturn(entry);
        when(gifts.grant(1L, 2L, 3L, new BigDecimal("8.88"))).thenReturn(new MemberLotteryGiftApi.Grant(7L, 8L));
        when(entries.selectById(1L)).thenReturn(entry);
        assertSame(entry, service.draw(1L, 3L));
        var sequence = inOrder(state, gifts, entries);
        sequence.verify(state).draw(1L, 3L);
        sequence.verify(gifts).grant(1L, 2L, 3L, new BigDecimal("8.88"));
        sequence.verify(entries).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }
    @Test void grantFailureKeepsPrizeForSafeRetry() {
        var entry = pending(); when(state.draw(1L, 3L)).thenReturn(entry);
        when(gifts.grant(anyLong(), anyLong(), anyLong(), any())).thenThrow(new IllegalStateException("暂不可用"));
        when(entries.selectById(1L)).thenReturn(entry);
        assertEquals(new BigDecimal("8.88"), service.draw(1L, 3L).getPrizeAmount());
        verify(entries).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }
    @Test void completedGrantDoesNotGrantAgain() {
        var entry = pending(); entry.setGrantStatus("DONE"); when(state.draw(1L, 3L)).thenReturn(entry);
        assertSame(entry, service.draw(1L, 3L)); verifyNoInteractions(gifts, entries);
    }
    private ConsumptionLotteryEntryDO pending() {
        var e = new ConsumptionLotteryEntryDO(); e.setId(1L); e.setOrderId(2L); e.setMemberId(3L);
        e.setPrizeAmount(new BigDecimal("8.88")); e.setGrantStatus("PENDING"); return e;
    }
}

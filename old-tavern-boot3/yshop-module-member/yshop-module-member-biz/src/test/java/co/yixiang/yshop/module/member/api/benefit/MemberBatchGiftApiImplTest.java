package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.benefit.*;
import co.yixiang.yshop.module.member.dal.mysql.benefit.*;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MemberBatchGiftApiImplTest {
    @BeforeAll static void initLambdaMetadata() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), "batch-gift-use"),
                MemberBatchGiftUsageDO.class);
    }
    MemberGiftMapper gifts=mock(MemberGiftMapper.class);
    MemberBatchGiftUsageMapper usages=mock(MemberBatchGiftUsageMapper.class);
    MemberUserMapper members=mock(MemberUserMapper.class);
    MemberBenefitLogMapper logs=mock(MemberBenefitLogMapper.class);
    MemberBatchGiftApiImpl service=new MemberBatchGiftApiImpl(gifts,usages,members,logs);
    MemberGiftDO source;
    MemberBatchGiftUsageDO usage;
    @BeforeEach void setup() {
        source=new MemberGiftDO();source.setId(7L);source.setMemberId(1L);source.setAmount(new BigDecimal("20.00"));
        source.setRemainAmount(new BigDecimal("12.00"));source.setExpireTime(LocalDateTime.now().plusDays(2));source.setStatus(0);
        usage=new MemberBatchGiftUsageDO();usage.setId(11L);usage.setMemberId(1L);usage.setOrderId(2L);usage.setBatchId(3L);usage.setGiftId(7L);
        usage.setAmount(new BigDecimal("8.00"));usage.setReturnedAmount(BigDecimal.ZERO);usage.setExpireTime(source.getExpireTime());
        when(usages.selectList(any())).thenReturn(List.of(usage));when(gifts.selectForReturn(eq(1L),anyList())).thenReturn(List.of(source));
        when(gifts.updateById(any())).thenReturn(1);when(usages.updateById(any())).thenReturn(1);
        when(members.incGiftRemain(anyLong(),any())).thenReturn(1);when(members.decGiftRemain(anyLong(),any())).thenReturn(1);
    }
    @Test void partialRefundReturnsOnlySurplusAndRetryDoesNotReturnAgain() {
        assertEquals(0,new BigDecimal("3.00").compareTo(service.retain(1L,2L,3L,new BigDecimal("3.00"),9L)));
        assertEquals(0,new BigDecimal("17.00").compareTo(source.getRemainAmount()));
        assertEquals(0,new BigDecimal("5.00").compareTo(usage.getReturnedAmount()));
        service.retain(1L,2L,3L,new BigDecimal("3.00"),9L);
        verify(members,times(1)).incGiftRemain(1L,new BigDecimal("5.00"));
        verify(logs,times(1)).insert(any(MemberBenefitLogDO.class));
    }
    @Test void expiredSourceIsRestoredWithoutCreatingUsableBalance() {
        source.setExpireTime(LocalDateTime.now().minusDays(1));usage.setExpireTime(source.getExpireTime());
        assertEquals(0,BigDecimal.ZERO.compareTo(service.retain(1L,2L,3L,BigDecimal.ZERO,9L)));
        assertEquals(2,source.getStatus());verify(members,never()).incGiftRemain(anyLong(),any());
        assertEquals(0,new BigDecimal("20.00").compareTo(source.getRemainAmount()));
    }
    @Test void permanentGiftCanBeConsumedAndReturnedToItsSource() {
        source.setExpireTime(null); usage.setExpireTime(null);
        assertEquals(0, BigDecimal.ZERO.compareTo(service.retain(1L, 2L, 3L, BigDecimal.ZERO, 9L)));
        assertEquals(0, source.getStatus());
        assertEquals(0, new BigDecimal("20.00").compareTo(source.getRemainAmount()));
        verify(members).incGiftRemain(1L, new BigDecimal("8.00"));
        when(usages.selectList(any())).thenReturn(List.of());
        when(gifts.selectActiveForUpdate(1L)).thenReturn(List.of(source));
        assertEquals(0, new BigDecimal("2.00").compareTo(service.consume(1L, 4L, 5L, new BigDecimal("2.00"))));
        verify(usages).insert(argThat((MemberBatchGiftUsageDO row) -> row.getExpireTime() == null));
    }
    @Test void missingOriginalSourceBlocksWholeAdjustment() {
        when(gifts.selectForReturn(eq(1L),anyList())).thenReturn(List.of());
        assertThrows(RuntimeException.class,()->service.retain(1L,2L,3L,BigDecimal.ZERO,9L));
        verify(gifts,never()).updateById(any());verify(members,never()).incGiftRemain(anyLong(),any());
    }
    @Test void twoBatchesUseSeparateUsageKeysUnderOneOrder() {
        when(usages.selectList(any())).thenReturn(List.of());when(gifts.selectActiveForUpdate(1L)).thenReturn(List.of(source));
        service.consume(1L,2L,3L,new BigDecimal("2.00"));service.consume(1L,2L,4L,new BigDecimal("3.00"));
        var rows=ArgumentCaptor.forClass(MemberBatchGiftUsageDO.class);verify(usages,times(2)).insert(rows.capture());
        assertEquals(List.of(3L,4L),rows.getAllValues().stream().map(MemberBatchGiftUsageDO::getBatchId).toList());
        assertTrue(rows.getAllValues().stream().allMatch(x->x.getOrderId().equals(2L)));
        assertEquals(0,new BigDecimal("7.00").compareTo(source.getRemainAmount()));
    }
    @Test void mergeReassignsUsageOrderWithoutConsumingOrReturningAgain() {
        when(usages.update(isNull(), any())).thenReturn(1);
        service.reassignOrder(2L, 20L);
        verify(usages).update(isNull(), any());
        verify(usages, never()).insert(any(MemberBatchGiftUsageDO.class));
        verify(members, never()).incGiftRemain(anyLong(), any());
        verify(members, never()).decGiftRemain(anyLong(), any());
    }
}

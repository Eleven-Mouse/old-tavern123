package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.operation.*;
import co.yixiang.yshop.module.member.dal.mysql.operation.*;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitLogMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.LocalDateTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberDrinkBenefitApiImplTest {
    @BeforeAll static void initLambdaMetadata() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), "drink-use"),
                MemberDrinkUseDO.class);
    }
    @InjectMocks MemberDrinkBenefitApiImpl api;
    @Mock MemberDrinkGrantMapper grants;
    @Mock MemberDrinkUseMapper uses;
    @Mock MemberBenefitLogMapper logMapper;
    MemberDrinkGrantDO grant() {
        var g = new MemberDrinkGrantDO(); g.setId(8L); g.setMemberId(1L); g.setProductId(3L); g.setConfigId(4L);
        g.setName("指定赠饮"); g.setQuantity(2); g.setRemaining(2); g.setExpireTime(LocalDateTime.now().plusDays(1)); return g;
    }
    @Test void availableOnlyListsAssignedInstances() {
        when(grants.selectList(any())).thenReturn(List.of(grant()));
        assertEquals(List.of(new MemberDrinkBenefitApi.DrinkBenefit(8L, "指定赠饮（剩余2杯）")), api.available(1L, 2L, 3L));
        assertTrue(api.available(0L, 2L, 3L).isEmpty());
    }
    @Test void redeemChecksOwnershipExpiryAndRemainingBeforeWriting() {
        var g = grant(); when(grants.selectOne(any())).thenReturn(g);
        assertThrows(RuntimeException.class, () -> api.redeem(2L, 2L, 3L, 8L, 9L, "酒", "request_one", 5L));
        g.setExpireTime(LocalDateTime.now().minusSeconds(1));
        assertThrows(RuntimeException.class, () -> api.redeem(1L, 2L, 3L, 8L, 9L, "酒", "request_one", 5L));
        g.setExpireTime(LocalDateTime.now().plusDays(1)); g.setRemaining(0);
        assertThrows(RuntimeException.class, () -> api.redeem(1L, 2L, 3L, 8L, 9L, "酒", "request_one", 5L));
        verify(grants, never()).updateById(any()); verify(uses, never()).insert(any(MemberDrinkUseDO.class));
    }
    @Test void differentRequestsCanConsumeTwoCupsInSameOrder() {
        var g = grant(); when(grants.selectOne(any())).thenReturn(g);
        api.redeem(1L, 2L, 3L, 8L, 9L, "酒", "request_one", 5L);
        api.redeem(1L, 2L, 3L, 8L, 9L, "酒", "request_two", 5L);
        assertEquals(0, g.getRemaining()); verify(uses,times(2)).insert(any(MemberDrinkUseDO.class));
        assertThrows(RuntimeException.class, () -> api.redeem(1L, 2L, 3L, 8L, 9L, "酒", "request_three", 5L));
    }
    @Test void mergeAndWholeItemSplitReassignExistingDrinkFactWithoutNewConsumption() {
        when(uses.update(isNull(), any())).thenReturn(1);
        when(uses.selectCount(any())).thenReturn(1L);
        api.reassignOrder(2L, 20L);
        api.reassignItem(2L, 20L, 3L, 30L, 9L, 90L);
        assertTrue(api.hasUsage(20L, 90L));
        verify(uses, times(2)).update(isNull(), any());
        verify(uses, never()).insert(any(MemberDrinkUseDO.class));
    }
}

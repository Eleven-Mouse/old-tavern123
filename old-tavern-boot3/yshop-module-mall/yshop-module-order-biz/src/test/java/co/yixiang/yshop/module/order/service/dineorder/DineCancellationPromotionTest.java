package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.member.api.benefit.MemberPromotionGiftReturnApi;
import co.yixiang.yshop.module.member.api.benefit.MemberDrinkBenefitApi;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderStateReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import co.yixiang.yshop.module.store.api.reminder.OperationReminderApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DineCancellationPromotionTest {
    @Spy @InjectMocks private DineOrderServiceImpl service;
    @Mock private StoreOrderMapper storeOrderMapper;
    @Mock private TableRuntimeApi tableRuntimeApi;
    @Mock private StoreOrderStatusService orderStatusService;
    @Mock private OperationReminderApi operationReminders;
    @Mock private MemberPromotionGiftReturnApi promotionGiftReturnApi;
    @Mock private MemberDrinkBenefitApi memberDrinkBenefitApi;
    private StoreOrderDO order;
    private DineOrderStateReqVO request;

    @BeforeEach
    void setup() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), StoreOrderDO.class);
        order = StoreOrderDO.builder().id(1L).uid(7L).shopId(3L).tableId(2L).dineType(1)
                .orderState(10).stateVersion(0).giftAmount(new BigDecimal("5.00")).build();
        request = new DineOrderStateReqVO();
        request.setTargetState(-10); request.setExpectedVersion(0); request.setReason("顾客取消");
        when(storeOrderMapper.selectById(1L)).thenReturn(order);
    }

    @Test
    void cancellation_shouldReturnPromotionBeforePublishing() {
        when(storeOrderMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        when(promotionGiftReturnApi.returnForCancellation(7L, 1L, new BigDecimal("5.00"), 9L))
                .thenReturn(new MemberPromotionGiftReturnApi.ReturnResult(false, new BigDecimal("5.00"), BigDecimal.ZERO));
        doNothing().when(service).publishOrderSync(1L);
        service.advanceState(1L, 9L, request);
        InOrder sequence = inOrder(storeOrderMapper, memberDrinkBenefitApi, promotionGiftReturnApi, service);
        sequence.verify(storeOrderMapper).update(isNull(), any(LambdaUpdateWrapper.class));
        sequence.verify(memberDrinkBenefitApi).returnForCancellation(1L, null);
        sequence.verify(promotionGiftReturnApi).returnForCancellation(7L, 1L, new BigDecimal("5.00"), 9L);
        sequence.verify(service).publishOrderSync(1L);
    }

    @Test
    void versionConflict_shouldNotReturnPromotion() {
        when(storeOrderMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(0);
        assertThrows(RuntimeException.class, () -> service.advanceState(1L, 9L, request));
        verifyNoInteractions(promotionGiftReturnApi);
    }

    @Test
    void alreadyCancelled_shouldNotReturnAgain() {
        order.setOrderState(-10);
        assertThrows(RuntimeException.class, () -> service.advanceState(1L, 9L, request));
        verifyNoInteractions(promotionGiftReturnApi);
    }

    @Test
    void manualReview_shouldCreateOperationReminder() {
        order.setOrderState(20);
        when(storeOrderMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        when(promotionGiftReturnApi.returnForCancellation(7L, 1L, new BigDecimal("5.00"), 9L))
                .thenReturn(new MemberPromotionGiftReturnApi.ReturnResult(true, BigDecimal.ZERO, BigDecimal.ZERO));
        doNothing().when(service).publishOrderSync(1L);
        service.advanceState(1L, 9L, request);
        verify(operationReminders).createOrReopen(eq(3L), eq(1L), eq("MEMBER_GIFT_RETURN_REVIEW"), anyString(), anyString());
    }

    @Test
    void returnFailure_shouldNotPublishCancellation() {
        when(storeOrderMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        when(promotionGiftReturnApi.returnForCancellation(anyLong(), anyLong(), any(), anyLong()))
                .thenThrow(new IllegalStateException("返还失败"));
        assertThrows(IllegalStateException.class, () -> service.advanceState(1L, 9L, request));
        verify(service, never()).publishOrderSync(anyLong());
        verifyNoInteractions(orderStatusService);
    }

    @Test
    void paidOrder_shouldNotCancelOrReturnPromotion() {
        order.setPaid(1);
        assertThrows(RuntimeException.class, () -> service.advanceState(1L, 9L, request));
        verifyNoInteractions(promotionGiftReturnApi);
        verify(storeOrderMapper, never()).update(isNull(), any(LambdaUpdateWrapper.class));
    }
}

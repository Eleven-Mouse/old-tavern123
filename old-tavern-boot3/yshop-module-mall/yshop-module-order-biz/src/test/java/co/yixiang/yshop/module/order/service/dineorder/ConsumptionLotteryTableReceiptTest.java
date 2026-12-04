package co.yixiang.yshop.module.order.service.dineorder;

import cn.binarywang.wx.miniapp.api.WxMaService;
import co.yixiang.yshop.module.order.dal.dataobject.settlement.DineSettlementDO;
import co.yixiang.yshop.module.order.dal.dataobject.settlement.DineSettlementLineDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.settlement.DineSettlementMapper;
import co.yixiang.yshop.module.order.dal.mysql.settlement.DineSettlementLineMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import co.yixiang.yshop.module.store.api.reminder.OperationReminderApi;
import co.yixiang.yshop.module.store.api.table.TableBillContextApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.egzosn.pay.spring.boot.core.PayServiceManager;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import java.math.BigDecimal;
import java.util.List;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ConsumptionLotteryTableReceiptTest {
    @Test void groupedConfirmationSnapshotsAllocationOnceOnReplay() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "lottery-table"), StoreOrderDO.class);
        var settlements = mock(DineSettlementMapper.class); var lines = mock(DineSettlementLineMapper.class);
        var orders = mock(StoreOrderMapper.class); var receipts = mock(ConsumptionLotteryReceiptService.class);
        var service = new DineTableCheckoutService(settlements, lines, orders, mock(TableRuntimeApi.class),
                mock(TableBillContextApi.class), mock(DineTableBillService.class), mock(DineOrderService.class),
                mock(StoreOrderStatusService.class), mock(OperationReminderApi.class), mock(DinePaymentGateway.class),
                mock(PayServiceManager.class), mock(WxMaService.class), mock(PlatformTransactionManager.class));
        ReflectionTestUtils.setField(service, "lotteryReceipts", receipts);
        var head = new DineSettlementDO(); head.setId(1L); head.setTableId(2L); head.setTableSessionId(3L);
        head.setStatus("OFFLINE_PENDING"); head.setPayType("offline"); head.setAmount(new BigDecimal("98.00"));
        var line = new DineSettlementLineDO(); line.setOrderId(4L); line.setOrderVersion(1); line.setAmount(new BigDecimal("98.00"));
        var order = StoreOrderDO.builder().id(4L).dineModel(2).build();
        when(lines.selectList(any())).thenReturn(List.of(line)); when(orders.update(isNull(), any())).thenReturn(1);
        when(orders.selectById(4L)).thenReturn(order);
        service.paid(head, "offline", new BigDecimal("98.00"), 5L);
        service.paid(head, "offline", new BigDecimal("98.00"), 5L);
        verify(receipts, times(1)).capture(eq(order), eq(new BigDecimal("98.00")), any(java.time.LocalDateTime.class));
        verify(orders, times(1)).update(isNull(), any());
    }
}

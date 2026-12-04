package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineTableCheckoutReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.settlement.*;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.settlement.*;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import co.yixiang.yshop.module.store.api.table.TableBillContextApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.store.api.reminder.OperationReminderApi;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DineTableCheckoutTransactionTest {
    private JdbcTemplate sql;
    private StoreOrderMapper orders;
    private DineSettlementMapper settlements;
    private DineTableCheckoutService service;
    private DineTableCheckoutService target;
    private DataSourceTransactionManager transactions;
    private StoreOrderStatusService audit;
    private DinePaymentGateway gateway;

    @BeforeEach
    void setup() throws Exception {
        var database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:table-checkout-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000");
        sql = new JdbcTemplate(database);
        transactions = new DataSourceTransactionManager(database);
        var configuration = new MybatisConfiguration();
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(database); factory.setConfiguration(configuration);
        var sessionFactory = factory.getObject();
        for (var mapper : new Class<?>[]{StoreOrderMapper.class, DineSettlementMapper.class, DineSettlementLineMapper.class}) configuration.addMapper(mapper);
        var session = new SqlSessionTemplate(sessionFactory);
        orders = session.getMapper(StoreOrderMapper.class);
        settlements = session.getMapper(DineSettlementMapper.class);
        for (var type : new Class<?>[]{StoreOrderDO.class, DineSettlementDO.class, DineSettlementLineDO.class}) createTable(type);
        sql.execute("CREATE UNIQUE INDEX uk_active ON yshop_dine_settlement(active_key)");
        sql.execute("CREATE UNIQUE INDEX uk_request ON yshop_dine_settlement(request_id)");
        sql.execute("CREATE TABLE checkout_table_lock(id bigint PRIMARY KEY)");
        sql.update("INSERT INTO checkout_table_lock VALUES(5)");
        sql.update("INSERT INTO yshop_store_order(id,order_id,table_id,shop_id,table_session_id,dine_type,paid,order_state,state_version,total_price,coupon_price,pay_type) VALUES(10,'D10',5,1,100,1,0,50,1,30,2,'offline'),(11,'D11',5,1,100,1,0,50,1,17,0,'offline')");
        var tables = mock(TableRuntimeApi.class);
        when(tables.lockTables(anyList())).thenAnswer(inv -> { sql.queryForList("SELECT id FROM checkout_table_lock WHERE id=5 FOR UPDATE"); return List.of(); });
        when(tables.lockTableGroup(anyLong())).thenAnswer(inv ->
                tables.lockTables(java.util.Collections.singletonList(inv.getArgument(0, Long.class))));
        when(tables.resolvePrimaryTableId(anyLong())).thenAnswer(inv -> inv.getArgument(0));
        doAnswer(inv -> {
            if (!Long.valueOf(5).equals(inv.getArgument(0)) || !List.of("valid", "same-table").contains(inv.getArgument(1))) throw new ServiceException(403, "无权访问");
            return null;
        }).when(tables).validateAccess(anyLong(), anyString());
        var context = mock(TableBillContextApi.class);
        when(context.current(5L)).thenReturn(new TableBillContextApi.Context(5L, 1L, "A05", 100L));
        audit = mock(StoreOrderStatusService.class);
        gateway = mock(DinePaymentGateway.class);
        target = new DineTableCheckoutService(settlements, session.getMapper(DineSettlementLineMapper.class), orders,
                tables, context, mock(DineTableBillService.class), mock(DineOrderService.class), audit,
                mock(OperationReminderApi.class), gateway, mock(com.egzosn.pay.spring.boot.core.PayServiceManager.class),
                mock(cn.binarywang.wx.miniapp.api.WxMaService.class), transactions);
        var proxy = new ProxyFactory(target); proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(transactions, new AnnotationTransactionAttributeSource()));
        service = (DineTableCheckoutService) proxy.getProxy();
    }

    private void createTable(Class<?> type) {
        var info = TableInfoHelper.getTableInfo(type);
        var columns = new StringBuilder("id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY");
        for (var field : info.getFieldList()) {
            Class<?> t = field.getPropertyType();
            String ddl = t == BigDecimal.class ? "decimal(18,2)" : t == LocalDateTime.class ? "timestamp"
                    : t == Long.class ? "bigint" : t == Integer.class || t == Boolean.class ? "int" : "varchar(4096)";
            columns.append(", ").append(field.getColumn()).append(" ").append(ddl);
            if (field.getProperty().equals("deleted")) columns.append(" DEFAULT 0");
        }
        sql.execute("CREATE TABLE " + info.getTableName() + " (" + columns + ")");
    }

    private DineTableCheckoutReqVO request() {
        var req = new DineTableCheckoutReqVO(); req.setTableId(5L); req.setTableSessionToken("valid"); req.setRequestId(UUID.randomUUID().toString());
        req.setSnapshot(DineTableCheckoutService.snapshot(orders.selectList(new LambdaQueryWrapper<StoreOrderDO>().orderByAsc(StoreOrderDO::getId))));
        return req;
    }

    private DineSettlementDO online(DineTableCheckoutReqVO req) {
        return new TransactionTemplate(transactions).execute(s -> target.reserve(req, "weixin", "wx_miniapp"));
    }

    @Test
    void offlineFreezesAllAllocationsAndStaffConfirmsOnce() {
        var req = request();
        var result = service.offline(req);
        assertEquals(new BigDecimal("45.00"), result.get("amount"));
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_settlement_line", Integer.class));
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE pay_type='table_checkout_offline' AND paid=0 AND order_state=60", Integer.class));
        assertEquals(result.get("settlementNo"), service.offline(req).get("settlementNo"));
        assertThrows(ServiceException.class, () -> service.confirmOfflineIfActive(5L, 9L, Map.of(10L, 1, 11L, 1)));
        assertTrue(service.confirmOfflineIfActive(5L, 9L, Map.of(10L, 2, 11L, 2)));
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE paid=1 AND order_state=70", Integer.class));
        assertEquals(new BigDecimal("45.00"), sql.queryForObject("SELECT SUM(pay_price) FROM yshop_store_order", BigDecimal.class));
        assertNull(sql.queryForObject("SELECT active_key FROM yshop_dine_settlement", String.class));
    }

    @Test
    void wrongSnapshotUnservedAndLegacyPendingCannotStartSettlement() {
        var req = request(); req.setSnapshot("stale");
        assertThrows(ServiceException.class, () -> service.offline(req));
        sql.update("UPDATE yshop_store_order SET order_state=30 WHERE id=11");
        assertThrows(ServiceException.class, () -> service.offline(request()));
        sql.update("UPDATE yshop_store_order SET order_state=60,pay_type='online_pending_weixin' WHERE id=11");
        assertThrows(ServiceException.class, () -> service.offline(request()));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_settlement", Integer.class));
    }

    @Test
    void giftsCanReduceWholeTableToZeroAndOfflineConfirmationDoesNotCollectAgain() {
        sql.update("UPDATE yshop_store_order SET gift_amount=total_price-coupon_price");
        assertThrows(ServiceException.class, () -> online(request()));
        var req = request(); var result = service.offline(req);
        assertEquals(new BigDecimal("0.00"), result.get("amount"));
        assertEquals(result.get("settlementNo"), service.offline(req).get("settlementNo"));
        assertTrue(service.confirmOfflineIfActive(5L, 9L, Map.of(10L, 2, 11L, 2)));
        assertFalse(service.confirmOfflineIfActive(5L, 9L, Map.of(10L, 2, 11L, 2)));
        assertEquals(new BigDecimal("0.00"), sql.queryForObject("SELECT SUM(pay_price) FROM yshop_store_order", BigDecimal.class));
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE paid=1 AND order_state=70", Integer.class));
    }

    @Test
    void callbackChecksAmountAndChannelAndDuplicateDoesNotChargeAgain() {
        var head = online(request());
        assertThrows(ServiceException.class, () -> service.confirmOnline(head.getSettlementNo(), "weixin", new BigDecimal("44.99")));
        assertThrows(ServiceException.class, () -> service.confirmOnline(head.getSettlementNo(), "alipay", new BigDecimal("45.00")));
        service.confirmOnline(head.getSettlementNo(), "weixin", new BigDecimal("45.00"));
        service.confirmOnline(head.getSettlementNo(), "weixin", new BigDecimal("45.00"));
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE paid=1 AND state_version=3", Integer.class));
        verify(audit, times(2)).create(eq(0L), anyLong(), eq("TABLE_PAYMENT"), anyString(), isNull());
    }

    @Test
    void failureOnSecondOrderRollsBackWholePaymentAndHead() {
        var head = online(request());
        doThrow(new IllegalStateException("audit unavailable")).when(audit).create(eq(0L), eq(11L), eq("TABLE_PAYMENT"), anyString(), isNull());
        assertThrows(IllegalStateException.class, () -> service.confirmOnline(head.getSettlementNo(), "weixin", new BigDecimal("45.00")));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE paid=1", Integer.class));
        assertEquals("ONLINE_PENDING", sql.queryForObject("SELECT status FROM yshop_dine_settlement", String.class));
    }

    @Test
    void twoCustomersCannotCreateTwoActiveSettlements() throws Exception {
        var first = request(); var second = request();
        var pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (var req : List.of(first, second)) results.add(pool.submit(() -> { start.await(); try { service.offline(req); return true; } catch (ServiceException e) { return false; } }));
            start.countDown();
            int success = 0;
            for (var result : results) if (result.get(10, TimeUnit.SECONDS)) success++;
            assertEquals(1, success);
            assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_settlement", Integer.class));
        } finally { pool.shutdownNow(); }
    }

    @Test
    void cancelOfflineReleasesOrdersAndRejectsForeignToken() {
        var req = request(); req.setSettlementNo((String) service.offline(req).get("settlementNo"));
        req.setTableSessionToken("foreign");
        assertThrows(ServiceException.class, () -> service.cancelOffline(req));
        req.setTableSessionToken("valid");
        service.cancelOffline(req);
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE paid=0 AND order_state=50 AND pay_type='offline'", Integer.class));
        assertEquals("CLOSED", sql.queryForObject("SELECT status FROM yshop_dine_settlement", String.class));
    }

    @Test
    void orderNotExistConfirmedTwice_shouldSwitchOfflineWithoutClose() {
        var req = request(); req.setSettlementNo(online(req).getSettlementNo());
        when(gateway.query(any())).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.NOT_FOUND, null),
                new DinePaymentGateway.Result(DinePaymentGateway.State.NOT_FOUND, null));
        assertEquals("OFFLINE_PENDING", service.reconcile(req, true).get("status"));
        verify(gateway, never()).close(any());
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE pay_type='table_checkout_offline' AND paid=0 AND order_state=60", Integer.class));
    }

    @Test
    void orderNotExistThenUnpaid_shouldKeepOnlinePending() {
        var req = request(); req.setSettlementNo(online(req).getSettlementNo());
        when(gateway.query(any())).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.NOT_FOUND, null),
                new DinePaymentGateway.Result(DinePaymentGateway.State.UNPAID, null));
        assertEquals("ONLINE_PENDING", service.reconcile(req, true).get("status"));
        verify(gateway, never()).close(any());
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE pay_type='online_pending_table_weixin' AND paid=0", Integer.class));
    }

    @Test
    void uncertainOnlineResultCannotSwitchOffline() {
        var req = request(); req.setSettlementNo(online(req).getSettlementNo());
        when(gateway.query(any())).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.UNKNOWN, null));
        assertEquals("ONLINE_PENDING", service.reconcile(req, true).get("status"));
        verify(gateway, never()).close(any());
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE pay_type='online_pending_table_weixin'", Integer.class));
    }

    @Test
    void verifiedCloseAllowsOfflineAndLateCallbackCannotSettleAgain() {
        var req = request(); req.setSettlementNo(online(req).getSettlementNo());
        when(gateway.query(any())).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.UNPAID, null), new DinePaymentGateway.Result(DinePaymentGateway.State.CLOSED, null));
        when(gateway.close(any())).thenReturn(true);
        assertEquals("OFFLINE_PENDING", service.reconcile(req, true).get("status"));
        assertThrows(ServiceException.class, () -> service.confirmOnline(req.getSettlementNo(), "weixin", new BigDecimal("45.00")));
        assertTrue(service.confirmOfflineIfActive(5L, 9L, Map.of(10L, 3, 11L, 3)));
    }

    @Test
    void anotherCustomerAtSameTableCanQueryPendingPayment() {
        var req = request(); req.setSettlementNo(online(req).getSettlementNo());
        req.setTableSessionToken("same-table");
        req.setRequestId("");
        when(gateway.query(any())).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.UNKNOWN, null));
        assertEquals("ONLINE_PENDING", service.reconcile(req, false).get("status"));
        verify(gateway).query(any());
        verify(gateway, never()).close(any());
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE paid=1", Integer.class));
    }

    @Test
    void foreignTokenAndDifferentTableCannotQueryPayment() {
        var req = request(); req.setSettlementNo(online(req).getSettlementNo());
        req.setTableSessionToken("foreign");
        assertThrows(ServiceException.class, () -> service.reconcile(req, false));
        req.setTableSessionToken("valid"); req.setTableId(6L);
        assertThrows(ServiceException.class, () -> service.reconcile(req, false));
        verifyNoInteractions(gateway);
    }

    @Test
    void laterTableSessionCannotQueryPreviousSettlement() {
        var req = request(); req.setSettlementNo(online(req).getSettlementNo());
        req.setTableSessionToken("same-table");
        sql.update("UPDATE yshop_dine_settlement SET table_session_id=99");
        assertThrows(ServiceException.class, () -> service.reconcile(req, false));
        verifyNoInteractions(gateway);
    }

    @Test
    void anotherCustomerCanSwitchOfflineOnlyAfterVerifiedClose() {
        var req = request(); req.setSettlementNo(online(req).getSettlementNo());
        req.setTableSessionToken("same-table"); req.setRequestId("");
        when(gateway.query(any())).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.UNPAID, null),
                new DinePaymentGateway.Result(DinePaymentGateway.State.CLOSED, null));
        when(gateway.close(any())).thenReturn(true);
        assertEquals("OFFLINE_PENDING", service.reconcile(req, true).get("status"));
        assertEquals("OFFLINE_PENDING", service.reconcile(req, true).get("status"));
        verify(gateway, times(1)).close(any());
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE pay_type='table_checkout_offline' AND paid=0 AND order_state=60", Integer.class));
        assertThrows(ServiceException.class, () -> service.confirmOnline(req.getSettlementNo(), "weixin", new BigDecimal("45.00")));
        assertTrue(service.confirmOfflineIfActive(5L, 9L, Map.of(10L, 3, 11L, 3)));
    }

    @Test
    void anotherCustomerCannotSwitchOfflineWhilePaymentIsUnknown() {
        var req = request(); req.setSettlementNo(online(req).getSettlementNo());
        req.setTableSessionToken("same-table");
        when(gateway.query(any())).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.UNKNOWN, null));
        assertEquals("ONLINE_PENDING", service.reconcile(req, true).get("status"));
        verify(gateway, never()).close(any());
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE pay_type='online_pending_table_weixin' AND paid=0", Integer.class));
    }

    @Test
    void anotherCustomerSwitchRequestReconcilesPaymentAlreadyReceived() {
        var req = request(); req.setSettlementNo(online(req).getSettlementNo());
        req.setTableSessionToken("same-table");
        when(gateway.query(any())).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.PAID, new BigDecimal("45.00")));
        assertEquals("PAID", service.reconcile(req, true).get("status"));
        verify(gateway, never()).close(any());
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE paid=1 AND order_state=70", Integer.class));
    }

    @Test
    void anotherCustomerCannotSwitchOfflineWithoutAcceptedClose() {
        var req = request(); req.setSettlementNo(online(req).getSettlementNo());
        req.setTableSessionToken("same-table");
        when(gateway.query(any())).thenReturn(new DinePaymentGateway.Result(DinePaymentGateway.State.UNPAID, null),
                new DinePaymentGateway.Result(DinePaymentGateway.State.CLOSED_UNVERIFIED, null));
        when(gateway.close(any())).thenReturn(false);
        assertEquals("ONLINE_PENDING", service.reconcile(req, true).get("status"));
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE pay_type='online_pending_table_weixin' AND paid=0", Integer.class));
    }

    @Test
    void invalidAccessCannotSwitchOfflineEvenWithOriginalTokenHash() {
        var req = request(); req.setSettlementNo(online(req).getSettlementNo());
        req.setTableSessionToken("foreign");
        sql.update("UPDATE yshop_dine_settlement SET session_hash=?", cn.hutool.crypto.digest.DigestUtil.sha256Hex("foreign"));
        assertThrows(ServiceException.class, () -> service.reconcile(req, true));
        sql.update("UPDATE yshop_dine_settlement SET session_hash=?", cn.hutool.crypto.digest.DigestUtil.sha256Hex("valid"));
        req.setTableSessionToken("valid"); req.setTableId(6L);
        assertThrows(ServiceException.class, () -> service.reconcile(req, true));
        req.setTableId(5L);
        sql.update("UPDATE yshop_dine_settlement SET table_session_id=99");
        assertThrows(ServiceException.class, () -> service.reconcile(req, true));
        sql.update("UPDATE yshop_dine_settlement SET table_session_id=100,shop_id=2");
        assertThrows(ServiceException.class, () -> service.reconcile(req, true));
        verifyNoInteractions(gateway);
    }

    @Test
    void anotherCustomerCannotCancelOfflineSettlement() {
        var req = request(); req.setSettlementNo(online(req).getSettlementNo());
        req.setTableSessionToken("same-table");
        sql.update("UPDATE yshop_dine_settlement SET status='OFFLINE_PENDING',pay_type='offline'");
        assertThrows(ServiceException.class, () -> service.cancelOffline(req));
        verifyNoInteractions(gateway);
    }

    @Test
    void originalTokenCanQueryPaidSettlementAfterTableSessionEnds() {
        var req = request(); req.setSettlementNo(online(req).getSettlementNo());
        service.confirmOnline(req.getSettlementNo(), "weixin", new BigDecimal("45.00"));
        assertEquals("PAID", service.reconcile(req, false).get("status"));
        verifyNoInteractions(gateway);
    }
}

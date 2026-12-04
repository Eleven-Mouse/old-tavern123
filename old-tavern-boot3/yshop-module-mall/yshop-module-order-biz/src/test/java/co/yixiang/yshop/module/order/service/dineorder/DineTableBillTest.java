package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.api.dineorder.TableBillApi;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.store.api.table.*;
import co.yixiang.yshop.module.store.dal.dataobject.table.*;
import co.yixiang.yshop.module.store.dal.dataobject.tablet.TabletDeviceDO;
import co.yixiang.yshop.module.store.dal.mysql.table.*;
import co.yixiang.yshop.module.store.service.table.TableRuntimeService;
import co.yixiang.yshop.module.store.service.tablet.TabletDeviceService;
import co.yixiang.yshop.module.store.service.tablet.TabletTableBillService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DineTableBillTest {
    private JdbcTemplate sql;
    private DineTableBillService service;
    private TableMapper tables;
    private TableBusinessSessionMapper sessions;
    private TableSessionMapper access;
    private TableRuntimeApi runtime;
    private TableBillContextApi context;
    private StoreOrderMapper orders;
    private StoreOrderCartInfoMapper items;
    private DataSourceTransactionManager transactions;

    @BeforeEach
    void setup() throws Exception {
        var database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:table-bill-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        sql = new JdbcTemplate(database);
        transactions = new DataSourceTransactionManager(database);
        var configuration = new MybatisConfiguration();
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(database); factory.setConfiguration(configuration);
        var sessionFactory = factory.getObject();
        for (var mapper : new Class<?>[]{TableMapper.class, TableSessionMapper.class, TableBusinessSessionMapper.class,
                StoreOrderMapper.class, StoreOrderCartInfoMapper.class}) configuration.addMapper(mapper);
        var session = new SqlSessionTemplate(sessionFactory);
        tables = session.getMapper(TableMapper.class);
        sessions = session.getMapper(TableBusinessSessionMapper.class);
        access = session.getMapper(TableSessionMapper.class);
        orders = session.getMapper(StoreOrderMapper.class);
        items = session.getMapper(StoreOrderCartInfoMapper.class);
        for (var type : new Class<?>[]{TableDO.class, TableSessionDO.class, TableBusinessSessionDO.class,
                StoreOrderDO.class, StoreOrderCartInfoDO.class}) createTable(type);
        context = new TableBillContextApiImpl(tables, sessions, access);
        runtime = new TableRuntimeService(tables, sessions, access, null, null, null);
        service = proxy(new DineTableBillService(context, runtime, orders, items, new ObjectMapper()));
        sql.update("INSERT INTO yshop_table(id,shop_id,table_code) VALUES(5,1,'A05'),(6,2,'B06')");
        sql.update("INSERT INTO yshop_table_business_session(id,table_id,shop_id) VALUES(100,5,1)");
        sql.update("INSERT INTO yshop_table_session(id,table_id,session_token,business_session_id,expire_time) VALUES(1,5,'valid',100,?)", LocalDateTime.now().plusHours(1));
    }

    private void createTable(Class<?> type) {
        var info = TableInfoHelper.getTableInfo(type);
        var columns = new StringBuilder("id bigint PRIMARY KEY");
        for (var field : info.getFieldList()) {
            var t = field.getPropertyType();
            String ddl = t == BigDecimal.class ? "decimal(18,2)" : t == LocalDateTime.class ? "timestamp"
                    : t == Long.class ? "bigint" : t == Integer.class || t == Boolean.class ? "int" : "varchar(4096)";
            columns.append(", ").append(field.getColumn()).append(" ").append(ddl);
            if (field.getProperty().equals("deleted")) columns.append(" DEFAULT 0");
        }
        sql.execute("CREATE TABLE " + info.getTableName() + " (" + columns + ")");
    }

    private DineTableBillService proxy(DineTableBillService target) {
        var proxy = new ProxyFactory(target); proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(transactions, new AnnotationTransactionAttributeSource()));
        return (DineTableBillService) proxy.getProxy();
    }

    private void order(long id, int state, int paid, long session) {
        sql.update("INSERT INTO yshop_store_order(id,order_id,shop_id,table_id,table_session_id,dine_type,order_state,paid,total_price,pay_price) VALUES(?,?,1,5,?,1,?,?,100,80)",
                id, "1980000000000000" + id, session, state, paid);
        sql.update("INSERT INTO yshop_store_order_cart_info(id,oid,title,number,price,cart_info) VALUES(?,?,'测试饮品',2,50,'少冰')", id, id);
    }

    @Test
    void currentSession_shouldIncludeAllBatchesAndPaidButExcludeOldOtherTableCancelledAndZeroLines() {
        order(1, 20, 0, 100); order(2, 60, 0, 100); order(3, 70, 1, 100);
        order(4, 20, 0, 99); order(5, 80, 0, 100); order(6, 20, 0, 100);
        order(7, 20, 0, 100); order(8, 20, 0, 100); order(9, 90, 0, 100);
        sql.update("UPDATE yshop_store_order SET shop_id=2 WHERE id=7");
        sql.update("UPDATE yshop_store_order SET dine_type=0 WHERE id=8");
        sql.update("UPDATE yshop_store_order SET table_id=6 WHERE id=6");
        sql.update("INSERT INTO yshop_store_order_cart_info(id,oid,title,number,price) VALUES(10,1,'已退',0,50),(11,1,'赠饮',1,0)");
        var bill = service.getForGuest(5L, "valid");
        assertEquals(3, bill.orders().size()); assertEquals(7, bill.quantity());
        assertEquals(new BigDecimal("80.00"), bill.paidAmount());
        assertEquals(new BigDecimal("200.00"), bill.unpaidAmount());
        assertEquals(2, bill.orders().get(0).items().size());
        assertEquals("19800000000000001", bill.orders().get(0).orderNo());
    }

    @Test
    void payable_shouldUseDiscountsAndFrozenOnlineAndPaidSnapshotsWithoutDoubleCounting() {
        order(1, 60, 0, 100); order(2, 60, 0, 100); order(3, 70, 1, 100);
        sql.update("UPDATE yshop_store_order SET deduction_price=10.01,coupon_price=5,voucher_amount=20,gift_amount=4.99 WHERE id=1");
        sql.update("UPDATE yshop_store_order SET pay_type='online_pending_weixin',payable_amount=88.88 WHERE id=2");
        sql.update("UPDATE yshop_store_order SET payable_amount=33.33 WHERE id=3");
        var bill = service.getForGuest(5L, "valid");
        assertEquals(new BigDecimal("148.88"), bill.unpaidAmount());
        assertEquals(new BigDecimal("88.88"), bill.onlinePendingAmount());
        assertEquals(new BigDecimal("33.33"), bill.paidAmount());
        assertEquals(new BigDecimal("117.79"), bill.discountAmount());
        assertFalse(bill.orders().get(0).onlinePending()); assertTrue(bill.orders().get(1).onlinePending());
    }

    @Test
    void overDiscount_shouldNeverExposeNegativeDueAndFreeGiftShouldRemainInQuantity() {
        order(1,60,0,100);
        sql.update("UPDATE yshop_store_order SET coupon_price=101 WHERE id=1");
        sql.update("UPDATE yshop_store_order_cart_info SET price=0 WHERE id=1");
        var bill = service.getCurrentBill(5L);
        assertEquals(new BigDecimal("0.00"),bill.unpaidAmount());
        assertEquals(new BigDecimal("100.00"),bill.discountAmount());
        assertEquals(2,bill.quantity());
    }

    @Test
    void noActiveSession_shouldReturnEmptyWithoutFallingBackToTableHistoryOrCreatingSession() {
        order(1, 20, 0, 100);
        sql.update("UPDATE yshop_table_business_session SET closed_time=CURRENT_TIMESTAMP");
        assertTrue(service.getCurrentBill(5L).orders().isEmpty());
        assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_table_business_session", Integer.class));
    }

    @Test
    void token_shouldRejectWrongTableExpiredClosedAndUnknown() {
        assertThrows(ServiceException.class, () -> service.getForGuest(6L, "valid"));
        assertThrows(ServiceException.class, () -> service.getForGuest(5L, "unknown"));
        sql.update("UPDATE yshop_table_session SET expire_time=?", LocalDateTime.now().minusSeconds(1));
        assertThrows(ServiceException.class, () -> service.getForGuest(5L, "valid"));
        sql.update("UPDATE yshop_table_session SET expire_time=?,closed_time=CURRENT_TIMESTAMP", LocalDateTime.now().plusHours(1));
        assertThrows(ServiceException.class, () -> service.getForGuest(5L, "valid"));
    }

    @Test
    void remarks_shouldExposeOnlySanitizedRemarkAndKeepDifferentLines() throws Exception {
        order(1,20,0,100);
        sql.update("UPDATE yshop_store_order SET mark='电话13812345678少冰' WHERE id=1");
        sql.update("UPDATE yshop_store_order_cart_info SET cart_info=? WHERE id=1", "{\"remark\":\"少糖13812345678\",\"mobile\":\"13812345678\",\"cost\":42}");
        sql.update("INSERT INTO yshop_store_order_cart_info(id,oid,title,number,price,cart_info) VALUES(2,1,'测试饮品',1,50,'多冰'),(3,1,'旧数据',1,0,'[{\"mobile\":\"13812345678\"}]')");
        var bill = service.getCurrentBill(5L);
        assertEquals(3,bill.orders().get(0).items().size());
        assertEquals("少糖***",bill.orders().get(0).items().get(0).remark());
        assertEquals("",bill.orders().get(0).items().get(2).remark());
        String encoded = new ObjectMapper().registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule()).writeValueAsString(bill);
        assertFalse(encoded.contains("13812345678")); assertFalse(encoded.contains("cost")); assertFalse(encoded.contains("uid"));
    }

    @Test
    void clearAndReopenDuringRead_shouldKeepTokenAndBillInSameSnapshot() throws Exception {
        order(1,20,0,100);
        var validated = new CountDownLatch(1); var releaseReader = new CountDownLatch(1);
        var writerStarted = new CountDownLatch(1);
        var guarded = mock(TableRuntimeApi.class);
        // 并桌改造后 getForGuest 以 lockTableGroup 为加锁入口（含主桌+并桌源桌），必须委托真实实现才能验证锁时序
        when(guarded.lockTableGroup(anyLong())).thenAnswer(call -> runtime.lockTableGroup(call.getArgument(0)));
        when(guarded.lockTables(anyList())).thenAnswer(call -> runtime.lockTables(call.getArgument(0)));
        doAnswer(call -> { runtime.validateAccess(5L,"valid"); validated.countDown(); assertTrue(releaseReader.await(5,TimeUnit.SECONDS)); return null; })
                .when(guarded).validateAccess(5L,"valid");
        var reader = proxy(new DineTableBillService(context, guarded, orders, items, new ObjectMapper()));
        var executor = Executors.newFixedThreadPool(2);
        try {
            var future = executor.submit(() -> reader.getForGuest(5L,"valid"));
            assertTrue(validated.await(5,TimeUnit.SECONDS));
            var writer = executor.submit(() -> new org.springframework.transaction.support.TransactionTemplate(transactions).execute(status -> {
                writerStarted.countDown();
                sql.queryForList("SELECT id FROM yshop_table WHERE id=5 FOR UPDATE");
                sql.update("UPDATE yshop_table_business_session SET closed_time=CURRENT_TIMESTAMP WHERE id=100");
                sql.update("UPDATE yshop_table_session SET closed_time=CURRENT_TIMESTAMP");
                sql.update("INSERT INTO yshop_table_business_session(id,table_id,shop_id) VALUES(101,5,1)");
                order(2,20,0,101);
                return true;
            }));
            assertTrue(writerStarted.await(5,TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> writer.get(100,TimeUnit.MILLISECONDS));
            releaseReader.countDown();
            var bill = future.get(5,TimeUnit.SECONDS);
            assertEquals(1,bill.orders().size()); assertEquals("19800000000000001",bill.orders().get(0).orderNo());
            assertTrue(writer.get(5,TimeUnit.SECONDS));
            assertThrows(ServiceException.class, () -> service.getForGuest(5L,"valid"));
        } finally { releaseReader.countDown(); executor.shutdownNow(); }
    }

    @Test
    void tablet_shouldRejectCrossShopBeforeReadingBill() {
        var devices = mock(TabletDeviceService.class); var bills = mock(TableBillApi.class);
        var device = new TabletDeviceDO(); device.setShopId(1L);
        when(devices.authenticate("device")).thenReturn(device);
        var tablet = new TabletTableBillService(devices,tables,bills);
        assertThrows(ServiceException.class, () -> tablet.read("device",6L));
        verifyNoInteractions(bills);
        tablet.read("device",5L); verify(bills).getCurrentBill(5L);
        when(devices.authenticate("bad")).thenThrow(new ServiceException(401,"失效"));
        assertThrows(ServiceException.class, () -> tablet.read("bad",5L));
        verifyNoMoreInteractions(bills);
    }

    @Test
    void activeToken_shouldReturnCurrentBillViaTokenEntry() {
        order(1, 20, 0, 100);
        var bill = service.getBillForToken(5L, "valid");
        assertEquals(1, bill.orders().size());
        assertEquals("19800000000000001", bill.orders().get(0).orderNo());
    }

    @Test
    void afterCheckout_shouldServeLastClosedBillToOriginalExpiredNotRequiredToken() {
        order(1, 70, 1, 100); order(2, 60, 0, 100);
        // 模拟整桌结账：业务会话与桌台访问令牌同时关闭。
        sql.update("UPDATE yshop_table_business_session SET closed_time = NOW() WHERE id = 100");
        sql.update("UPDATE yshop_table_session SET closed_time = NOW() WHERE id = 1");
        var bill = service.getBillForToken(5L, "valid");
        assertEquals(2, bill.orders().size());
        assertEquals(new BigDecimal("80.00"), bill.paidAmount());
        assertEquals(new BigDecimal("100.00"), bill.unpaidAmount());
        // 结账后当前开台视图应为空，证明走的是历史会话而非现开台。
        assertEquals(0, service.getCurrentBill(5L).orders().size());
    }

    @Test
    void afterCheckout_shouldRejectForeignOrExpiredToken() {
        order(1, 70, 1, 100);
        sql.update("UPDATE yshop_table_business_session SET closed_time = NOW() WHERE id = 100");
        assertThrows(ServiceException.class, () -> service.getBillForToken(5L, "foreign"));
        sql.update("UPDATE yshop_table_session SET expire_time = ? WHERE id = 1", java.time.LocalDateTime.now().minusMinutes(1));
        assertThrows(ServiceException.class, () -> service.getBillForToken(5L, "valid"));
    }

    @Test
    void releasedSourceReopensIndependentlyAndTargetClearCannotTouchNewGuests() {
        var state = mock(co.yixiang.yshop.module.order.api.table.TableOrderStateApi.class);
        when(state.activeOrders(anyLong())).thenReturn(java.util.List.of());
        var runtime = new TableRuntimeService(tables, sessions, access, state,
                mock(co.yixiang.yshop.module.store.dal.redis.table.TableStatusRedisDAO.class),
                mock(co.yixiang.yshop.module.infra.api.websocket.WebSocketSenderApi.class));
        sql.update("UPDATE yshop_table SET status=2,current_order_id=10 WHERE id=5");
        sql.update("UPDATE yshop_table SET status=4,shop_id=1,current_order_id=20 WHERE id=6");
        sql.update("INSERT INTO yshop_table_business_session(id,table_id,shop_id) VALUES(200,6,1)");
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactions);
        tx.executeWithoutResult(status -> runtime.releaseMergedSource(5L, 6L, 100L, 200L));
        assertEquals(0, sql.queryForObject("SELECT status FROM yshop_table WHERE id=5", Integer.class));
        assertNotNull(sql.queryForObject("SELECT closed_time FROM yshop_table_business_session WHERE id=100", LocalDateTime.class));
        assertEquals(200L, sql.queryForObject("SELECT merged_into_id FROM yshop_table_business_session WHERE id=100", Long.class));
        assertThrows(ServiceException.class, () -> service.getBillForToken(5L, "valid"));

        sql.update("INSERT INTO yshop_table_business_session(id,table_id,shop_id) VALUES(101,5,1)");
        sql.update("INSERT INTO yshop_table_session(id,table_id,session_token,business_session_id,expire_time) VALUES(2,5,'new-token',101,?)", LocalDateTime.now().plusHours(1));
        order(2, 20, 0, 101);
        sql.update("UPDATE yshop_table SET status=2,current_order_id=2 WHERE id=5");
        tx.executeWithoutResult(status -> { runtime.markSettled(6L); runtime.refresh(6L, true); });
        assertEquals(2, sql.queryForObject("SELECT status FROM yshop_table WHERE id=5", Integer.class));
        assertNull(sql.queryForObject("SELECT closed_time FROM yshop_table_business_session WHERE id=101", LocalDateTime.class));
        assertNull(sql.queryForObject("SELECT closed_time FROM yshop_table_session WHERE id=2", LocalDateTime.class));
        assertEquals(1, service.getBillForToken(5L, "new-token").orders().size());
        assertThrows(ServiceException.class, () -> service.getBillForToken(5L, "valid"));
    }

    @Test
    void failedTransactionRollsBackSourceReleaseAndAccessClosure() {
        var state = mock(co.yixiang.yshop.module.order.api.table.TableOrderStateApi.class);
        when(state.activeOrders(anyLong())).thenReturn(java.util.List.of());
        var runtime = new TableRuntimeService(tables, sessions, access, state,
                mock(co.yixiang.yshop.module.store.dal.redis.table.TableStatusRedisDAO.class),
                mock(co.yixiang.yshop.module.infra.api.websocket.WebSocketSenderApi.class));
        sql.update("UPDATE yshop_table SET status=2 WHERE id=5");
        sql.update("INSERT INTO yshop_table_business_session(id,table_id,shop_id) VALUES(200,6,2)");
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactions);
        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> {
            runtime.releaseMergedSource(5L, 6L, 100L, 200L);
            throw new IllegalStateException("模拟后续写入失败");
        }));
        assertEquals(2, sql.queryForObject("SELECT status FROM yshop_table WHERE id=5", Integer.class));
        assertNull(sql.queryForObject("SELECT closed_time FROM yshop_table_business_session WHERE id=100", LocalDateTime.class));
        assertNull(sql.queryForObject("SELECT merged_into_id FROM yshop_table_business_session WHERE id=100", Long.class));
        assertNull(sql.queryForObject("SELECT closed_time FROM yshop_table_session WHERE id=1", LocalDateTime.class));
    }

    @Test
    void staleRepeatableReadSnapshotCannotAuthorizeClosedToken() {
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactions);
        tx.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);
        tx.executeWithoutResult(status -> {
            assertNotNull(access.selectActiveByToken("valid"));
            var concurrent = new org.springframework.transaction.support.TransactionTemplate(transactions);
            concurrent.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            concurrent.executeWithoutResult(other -> sql.update("UPDATE yshop_table_session SET closed_time=CURRENT_TIMESTAMP WHERE id=1"));
            runtime.lockTables(java.util.List.of(5L));
            assertThrows(RuntimeException.class, () -> runtime.validateAccess(5L, "valid"));
        });
    }
}

package co.yixiang.yshop.module.order.service.production;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.order.controller.app.production.*;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.*;
import co.yixiang.yshop.module.order.dal.dataobject.production.*;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.*;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorderstatus.StoreOrderStatusDO;
import co.yixiang.yshop.module.order.dal.mysql.accounting.*;
import co.yixiang.yshop.module.order.dal.mysql.production.*;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorderstatus.StoreOrderStatusMapper;
import co.yixiang.yshop.module.order.service.accounting.DineProductionEventService;
import co.yixiang.yshop.module.order.service.dineorder.*;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import co.yixiang.yshop.module.store.api.table.*;
import co.yixiang.yshop.module.system.api.permission.PermissionApi;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DineTableProductionTest {
    private JdbcTemplate sql;
    private DineTableProductionService service;
    private DineProductionService single;
    private DineOrderService dine;
    private PermissionApi permissions;
    private TableBillContextApi sessions;
    private DineProductionEventService events;
    private DineBatchService batches;
    private final boolean mysql = Boolean.getBoolean("codex.production.mysql");

    @BeforeEach void setup() throws Exception {
        DataSource db;
        if (mysql) {
            db = new DriverManagerDataSource("jdbc:mysql://127.0.0.1:33386/codex_production_bulk_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai", "root", "");
        } else {
            var memory = new JdbcDataSource();
            memory.setURL("jdbc:h2:mem:table-production-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000");
            db = memory;
        }
        sql = new JdbcTemplate(db);
        if (mysql) {
            assertEquals("codex_production_bulk_test", sql.queryForObject("SELECT DATABASE()", String.class));
            assertEquals(33386, sql.queryForObject("SELECT @@port", Integer.class));
            assertTrue(sql.queryForObject("SELECT @@datadir", String.class).replace('\\', '/').endsWith("/tmp/table-production-bulk/mysql-data/"));
        }
        var config = new MybatisConfiguration(); config.setMapUnderscoreToCamelCase(true);
        var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(db); factory.setConfiguration(config);
        var sf = factory.getObject();
        for (Class<?> mapper : List.of(StoreOrderMapper.class, StoreOrderCartInfoMapper.class, StoreOrderStatusMapper.class,
                DineProductionMapper.class, DineProductionBulkRequestMapper.class, DineItemSnapshotMapper.class,
                DineProductionEventMapper.class, DineServingEventMapper.class)) config.addMapper(mapper);
        var template = new SqlSessionTemplate(sf);
        for (Class<?> type : List.of(StoreOrderDO.class, StoreOrderCartInfoDO.class, StoreOrderStatusDO.class,
                DineProductionDO.class, DineProductionBulkRequestDO.class, DineItemSnapshotDO.class,
                DineProductionEventDO.class, DineServingEventDO.class)) createTable(type);
        sql.execute("CREATE UNIQUE INDEX uk_bulk_request ON yshop_dine_production_bulk_request(request_id)");
        sql.execute("CREATE UNIQUE INDEX uk_item ON yshop_dine_production(item_id)");
        sql.execute("CREATE UNIQUE INDEX uk_output ON yshop_dine_production_event(order_id,item_id,request_key)");
        if (mysql) sql.execute("DROP TABLE IF EXISTS test_table_lock");
        sql.execute("CREATE TABLE test_table_lock(id bigint PRIMARY KEY)");
        sql.update("INSERT INTO test_table_lock VALUES(5)");
        sql.update("INSERT INTO yshop_store_order(id,table_id,table_session_id,shop_id,dine_type,paid,order_state,state_version) VALUES(10,5,50,2,1,0,20,1),(11,5,50,2,1,0,20,1)");
        sql.update("INSERT INTO yshop_store_order_cart_info(id,oid,product_id,spec,number,title) VALUES(100,10,8,'标准',3,'酒'),(101,11,9,'标准',2,'小食')");
        sql.update("INSERT INTO yshop_dine_item_snapshot(item_id,product_id,spec,unit_name) VALUES(100,8,'标准','杯'),(101,9,'标准','份')");
        permissions = mock(PermissionApi.class);
        when(permissions.hasAnyPermissions(anyLong(), any())).thenReturn(true);
        var tables = mock(TableRuntimeApi.class);
        when(tables.lockTableGroup(5L)).thenAnswer(call -> {
            sql.queryForObject("SELECT id FROM test_table_lock WHERE id=5 FOR UPDATE", Long.class);
            return List.of(new TableRuntimeApi.TableState(5L, 2L, "A01", 2, 10L, null));
        });
        doAnswer(call -> { sql.queryForObject("SELECT id FROM test_table_lock WHERE id=5 FOR UPDATE", Long.class); return List.of(); })
                .when(tables).lockTables(anyList());
        sessions = mock(TableBillContextApi.class);
        when(sessions.current(5L)).thenReturn(new TableBillContextApi.Context(5L, 2L, "A01", 50L));
        dine = mock(DineOrderService.class);
        doAnswer(call -> {
            var req = (co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderStateReqVO) call.getArgument(2);
            assertEquals(1, sql.update("UPDATE yshop_store_order SET order_state=?,state_version=state_version+1 WHERE id=? AND state_version=?", req.getTargetState(), call.getArgument(0), req.getExpectedVersion()));
            return null;
        }).when(dine).advanceState(anyLong(), anyLong(), any());
        events = spy(new DineProductionEventService(template.getMapper(DineProductionEventMapper.class),
                template.getMapper(DineItemSnapshotMapper.class), template.getMapper(StoreOrderCartInfoMapper.class),
                template.getMapper(DineProductionMapper.class), shop -> new BusinessDayRule("06:00")));
        var manager = new DataSourceTransactionManager(db);
        var json = new ObjectMapper().findAndRegisterModules();
        var target = new DineProductionService(template.getMapper(StoreOrderMapper.class), template.getMapper(StoreOrderCartInfoMapper.class),
                template.getMapper(DineProductionMapper.class), template.getMapper(StoreOrderStatusMapper.class), tables, dine, json, permissions, events);
        batches = mock(DineBatchService.class);
        ReflectionTestUtils.setField(target, "batches", batches);
        ReflectionTestUtils.setField(target, "servingEvents", template.getMapper(DineServingEventMapper.class));
        var proxy = new ProxyFactory(target); proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
        single = (DineProductionService) proxy.getProxy();
        service = new DineTableProductionService(template.getMapper(StoreOrderMapper.class), template.getMapper(StoreOrderCartInfoMapper.class),
                template.getMapper(DineProductionMapper.class), template.getMapper(DineProductionBulkRequestMapper.class), tables, sessions, batches,
                single, permissions, json, manager);
        login(3, 2);
    }

    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }

    @Test void servesReadyItemsAcrossOrdersAndReplaysWithoutServingNewOutput() {
        setupServing();
        var request = servingRequest();
        var result = service.serve(5L, request);
        assertEquals(3, result.quantity());
        assertEquals(2, result.lines().size());
        assertEquals(3, number("SELECT SUM(quantity) FROM yshop_dine_serving_event WHERE operator_id=3"));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_production_event"));
        assertEquals(2, number("SELECT served FROM yshop_dine_production WHERE item_id=100"));
        sql.update("UPDATE yshop_dine_production SET ready=3 WHERE item_id=100");
        assertEquals(result, service.serve(5L, request));
        assertEquals(3, number("SELECT SUM(quantity) FROM yshop_dine_serving_event"));
        assertEquals(1, service.serve(5L, servingRequest()).quantity());
    }

    @Test void servingKeepsOrderScopeAndRejectsChangedSnapshot() {
        setupServing();
        when(permissions.hasAnyPermissions(3L, "order:dine-order:query-all")).thenReturn(false);
        sql.update("UPDATE yshop_store_order SET server_id=3 WHERE id=10");
        var stale = servingRequest();
        sql.update("UPDATE yshop_dine_production SET ready=3 WHERE item_id=100");
        assertThrows(ServiceException.class, () -> service.serve(5L, stale));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_serving_event"));
        assertEquals(3, service.serve(5L, servingRequest()).quantity());
        assertEquals(0, number("SELECT served FROM yshop_dine_production WHERE item_id=101"));
    }

    @Test void secondServingWriteFailureRollsBackTheWholeTable() {
        setupServing();
        sql.execute("ALTER TABLE yshop_dine_serving_event ADD CONSTRAINT reject_test_line CHECK (item_id <> 101)");
        var request = servingRequest();
        assertThrows(org.springframework.dao.DataAccessException.class, () -> service.serve(5L, request));
        assertEquals(0, number("SELECT SUM(served) FROM yshop_dine_production"));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_serving_event"));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_production_bulk_request"));
    }

    private void setupServing() {
        sql.update("UPDATE yshop_store_order SET dine_model=2,order_state=30");
        sql.update("UPDATE yshop_store_order_cart_info SET batch_id=id+100");
        for (long orderId : List.of(10L, 11L)) {
            var batch = new DineOrderBatchDO();
            batch.setId(190L + orderId); batch.setOrderId(orderId); batch.setState(30);
            when(batches.list(orderId)).thenReturn(List.of(batch));
        }
        sql.update("INSERT INTO yshop_dine_production(order_id,item_id,product_id,spec,making,ready,served) "
                + "VALUES(10,100,8,'标准',0,2,0),(11,101,9,'标准',0,1,0)");
    }

    private TableServingRequest servingRequest() {
        var context = service.servingContext(5L);
        var request = new TableServingRequest();
        request.setBusinessSessionId(context.businessSessionId());
        request.setContextRevision(context.contextRevision());
        request.setRequestId(UUID.randomUUID().toString());
        return request;
    }

    @Test void startsEveryEligibleOrderAndReadyRecordsEachActualQuantityOnce() {
        assertEquals(5, service.context(5L).pending());
        var start = request("START");
        assertEquals(5, service.progress(5L, start).quantity());
        assertEquals(5, number("SELECT SUM(making) FROM yshop_dine_production"));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_production_event"));
        var ready = request("READY");
        var result = service.progress(5L, ready);
        assertEquals(5, result.quantity());
        assertEquals(result, service.progress(5L, ready));
        assertEquals(result, service.result(ready.getRequestId()));
        assertEquals(5, number("SELECT SUM(quantity) FROM yshop_dine_production_event WHERE maker_id=3"));
        assertEquals(3, number("SELECT SUM(quantity) FROM yshop_dine_production_event WHERE unit_name='杯'"));
        assertEquals(2, number("SELECT COUNT(*) FROM yshop_dine_production_bulk_request"));
        assertEquals(2, number("SELECT COUNT(*) FROM yshop_store_order WHERE order_state=40"));
        assertEquals(5, service.context(5L).waitingToServe());
    }

    @Test void newPendingOrUnconfirmedItemsNeverBecomeReady() {
        service.progress(5L, request("START"));
        sql.update("INSERT INTO yshop_store_order(id,table_id,table_session_id,shop_id,dine_type,paid,order_state,state_version) VALUES(12,5,50,2,1,0,10,1),(13,5,50,2,1,0,20,1)");
        sql.update("INSERT INTO yshop_store_order_cart_info(id,oid,product_id,spec,number) VALUES(102,12,8,'标准',2),(103,13,8,'标准',2)");
        var context = service.context(5L);
        assertEquals(2, context.waitingConfirmation()); assertEquals(2, context.pending()); assertEquals(5, context.making());
        assertEquals(5, service.progress(5L, request("READY")).quantity());
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_production WHERE item_id IN(102,103)"));
    }

    @Test void partialOutputThenBulkCountsRemainingForCurrentBartender() {
        service.progress(5L, request("START"));
        var part = new ProductionRequest(); part.setAction("READY"); part.setItemId(100L); part.setQuantity(1);
        part.setExpectedVersion(number("SELECT state_version FROM yshop_store_order WHERE id=10")); part.setRequestId("part-a");
        single.produce(10L, 3L, part);
        login(4, 2);
        assertEquals(4, service.progress(5L, request("READY")).quantity());
        assertEquals(1, number("SELECT SUM(quantity) FROM yshop_dine_production_event WHERE maker_id=3"));
        assertEquals(4, number("SELECT SUM(quantity) FROM yshop_dine_production_event WHERE maker_id=4"));
    }

    @Test void mixedConfirmedBatchesRemainOperableWhileNewBatchAwaitsConfirmation() {
        sql.update("UPDATE yshop_store_order SET dine_model=2,order_state=10 WHERE id=10");
        sql.update("UPDATE yshop_store_order_cart_info SET batch_id=200 WHERE id=100");
        sql.update("INSERT INTO yshop_store_order_cart_info(id,oid,product_id,spec,number,batch_id) VALUES(102,10,8,'标准',2,201)");
        var confirmed = new DineOrderBatchDO(); confirmed.setId(200L); confirmed.setOrderId(10L); confirmed.setState(20);
        var waiting = new DineOrderBatchDO(); waiting.setId(201L); waiting.setOrderId(10L); waiting.setState(10);
        when(batches.list(10L)).thenReturn(List.of(confirmed, waiting));
        doAnswer(call -> { sql.update("UPDATE yshop_store_order SET state_version=state_version+1 WHERE id=10"); return null; })
                .when(batches).refresh(10L, 3L);
        assertEquals(2, service.context(5L).waitingConfirmation());
        assertEquals(5, service.progress(5L, request("START")).quantity());
        assertEquals(0, number("SELECT making FROM yshop_dine_production WHERE item_id=102"));
        assertEquals(5, service.progress(5L, request("READY")).quantity());
        assertEquals(0, number("SELECT ready FROM yshop_dine_production WHERE item_id=102"));
        verify(batches, times(2)).refresh(10L, 3L);
    }

    @Test void parentAuditWriteFailureAlsoRollsBackAllProductionChanges() {
        sql.execute("ALTER TABLE yshop_dine_production_bulk_request ADD CONSTRAINT test_parent_failure CHECK(quantity < 0)");
        assertThrows(RuntimeException.class, () -> service.progress(5L, request("START")));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_production"));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_store_order_status"));
        assertEquals(2, number("SELECT COUNT(*) FROM yshop_store_order WHERE order_state=20 AND state_version=1"));
    }

    @Test void partialServingBetweenPartialAndBulkOutputDoesNotResetServedOrRecountLabor() {
        sql.update("UPDATE yshop_store_order SET dine_model=2 WHERE id=10");
        sql.update("UPDATE yshop_store_order_cart_info SET batch_id=200 WHERE id=100");
        var batch = new DineOrderBatchDO(); batch.setId(200L); batch.setOrderId(10L); batch.setState(30);
        when(batches.list(10L)).thenReturn(List.of(batch));
        // 首次读取尚无制作记录，因此先以已确认批次开始。
        batch.setState(20);
        doAnswer(call -> { sql.update("UPDATE yshop_store_order SET state_version=state_version+1 WHERE id=10"); return null; })
                .when(batches).refresh(10L, 3L);
        service.progress(5L, request("START"));
        var part = new ProductionRequest(); part.setItemId(100L); part.setAction("READY"); part.setQuantity(1);
        part.setExpectedVersion(number("SELECT state_version FROM yshop_store_order WHERE id=10")); part.setRequestId("partial-before-serve");
        single.produce(10L, 3L, part);
        var serving = new ServingRequest(); serving.setItemId(100L); serving.setQuantity(1);
        serving.setExpectedVersion(number("SELECT state_version FROM yshop_store_order WHERE id=10")); serving.setRequestId("serve-before-bulk");
        single.serve(10L, 3L, serving);
        assertEquals(0, service.context(5L).waitingToServe());
        assertEquals(4, service.progress(5L, request("READY")).quantity());
        assertEquals(1, number("SELECT served FROM yshop_dine_production WHERE item_id=100"));
        assertEquals(4, service.context(5L).waitingToServe());
        assertEquals(5, number("SELECT SUM(quantity) FROM yshop_dine_production_event"));
        assertEquals(1, number("SELECT COUNT(*) FROM yshop_dine_serving_event"));
    }

    @Test void concurrentPartialAndBulkCannotBothUseTheSameOrderVersion() throws Exception {
        var bulk = request("START");
        var part = new ProductionRequest(); part.setAction("START"); part.setItemId(100L); part.setQuantity(1);
        part.setExpectedVersion(1); part.setRequestId("single-race");
        var gate = new CountDownLatch(1); var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> attempt(gate, bulk));
            var b = pool.submit(() -> {
                login(3, 2); gate.await();
                try { single.produce(10L, 3L, part); return true; }
                catch (ServiceException failure) { assertEquals(409, failure.getCode()); return false; }
                finally { SecurityContextHolder.clearContext(); }
            });
            gate.countDown();
            assertNotEquals(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS));
            assertTrue(Set.of(1, 5).contains(number("SELECT SUM(making) FROM yshop_dine_production")));
        } finally { pool.shutdownNow(); }
    }

    @Test void staleRangeAndSessionCannotApplyToChangedTable() {
        var stale = request("START");
        sql.update("UPDATE yshop_store_order SET state_version=state_version+1 WHERE id=11");
        assertThrows(ServiceException.class, () -> service.progress(5L, stale));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_production"));
        var previous = request("START");
        when(sessions.current(5L)).thenReturn(new TableBillContextApi.Context(5L, 2L, "A01", 51L));
        assertThrows(ServiceException.class, () -> service.progress(5L, previous));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_production_bulk_request"));
    }

    @Test void lostReplyCanBeReplayedAfterSettlementAndClearButNotByAnotherEmployee() {
        var start = request("START"); var result = service.progress(5L, start);
        sql.update("UPDATE yshop_store_order SET order_state=70,paid=1");
        when(sessions.current(5L)).thenReturn(new TableBillContextApi.Context(5L, 2L, "A01", null));
        assertEquals(result, service.progress(5L, start));
        start.setAction("READY");
        assertThrows(ServiceException.class, () -> service.progress(5L, start));
        login(4, 2);
        assertThrows(ServiceException.class, () -> service.result(result.requestId()));
    }

    @Test void outputFailureOnSecondOrderRollsBackFirstOrderEventsAuditAndQuantities() {
        service.progress(5L, request("START"));
        int logCount = number("SELECT COUNT(*) FROM yshop_store_order_status");
        doThrow(new IllegalStateException("测试第二单事件失败")).when(events).recordReady(any(), argThat(item -> item.getId().equals(101L)), anyLong(), anyInt(), anyString());
        assertThrows(IllegalStateException.class, () -> service.progress(5L, request("READY")));
        assertEquals(5, number("SELECT SUM(making) FROM yshop_dine_production"));
        assertEquals(0, number("SELECT SUM(ready) FROM yshop_dine_production"));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_production_event"));
        assertEquals(logCount, number("SELECT COUNT(*) FROM yshop_store_order_status"));
        assertEquals(1, number("SELECT COUNT(*) FROM yshop_dine_production_bulk_request"));
    }

    @Test void concurrentSameRequestReturnsSameResultWithoutDuplicateFacts() throws Exception {
        service.progress(5L, request("START"));
        var ready = request("READY"); var gate = new CountDownLatch(1); var pool = Executors.newFixedThreadPool(2);
        try {
            Callable<DineTableProductionService.Result> task = () -> {
                login(3, 2); gate.await();
                try { return service.progress(5L, ready); } finally { SecurityContextHolder.clearContext(); }
            };
            var a = pool.submit(task); var b = pool.submit(task); gate.countDown();
            assertEquals(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS));
            assertEquals(5, number("SELECT SUM(quantity) FROM yshop_dine_production_event"));
        } finally { pool.shutdownNow(); }
    }

    @Test void concurrentDifferentRequestsWithSameRangeAcceptOnlyOne() throws Exception {
        var a = request("START"); var b = request("START"); var gate = new CountDownLatch(1); var pool = Executors.newFixedThreadPool(2);
        try {
            var fa = pool.submit(() -> attempt(gate, a)); var fb = pool.submit(() -> attempt(gate, b)); gate.countDown();
            assertNotEquals(fa.get(15, TimeUnit.SECONDS), fb.get(15, TimeUnit.SECONDS));
            assertEquals(5, number("SELECT SUM(making) FROM yshop_dine_production"));
            assertEquals(1, number("SELECT COUNT(*) FROM yshop_dine_production_bulk_request"));
        } finally { pool.shutdownNow(); }
    }

    @Test void checkoutUnknownHistoryAndPermissionsBlockBeforeAnyChange() {
        var request = request("START");
        sql.update("UPDATE yshop_store_order SET pay_type='online_pending_wechat' WHERE id=11");
        assertFalse(service.context(5L).disabledReason().isEmpty());
        assertThrows(ServiceException.class, () -> service.progress(5L, request));
        sql.update("UPDATE yshop_store_order SET pay_type=null,order_state=30 WHERE id=11");
        assertThrows(ServiceException.class, () -> service.context(5L));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_production"));
        when(permissions.hasAnyPermissions(3L, "order:dine-order:production")).thenReturn(false);
        assertThrows(ServiceException.class, () -> service.context(5L));
        login(3, 9);
        assertThrows(ServiceException.class, () -> service.context(5L));
    }

    private boolean attempt(CountDownLatch gate, TableProductionRequest request) throws Exception {
        login(3, 2); gate.await();
        try { service.progress(5L, request); return true; }
        catch (ServiceException failure) { assertEquals(409, failure.getCode()); return false; }
        finally { SecurityContextHolder.clearContext(); }
    }

    private TableProductionRequest request(String action) {
        var context = service.context(5L); var request = new TableProductionRequest();
        request.setAction(action); request.setBusinessSessionId(context.businessSessionId());
        request.setContextRevision(context.contextRevision()); request.setRequestId(UUID.randomUUID().toString());
        return request;
    }

    private void login(long id, long shop) {
        var user = new LoginUser(); user.setId(id); user.setShopId(shop); user.setUserType(2);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    private int number(String query) { return sql.queryForObject(query, Integer.class); }

    private void createTable(Class<?> type) {
        var info = TableInfoHelper.getTableInfo(type);
        if (mysql) sql.execute("DROP TABLE IF EXISTS " + info.getTableName());
        var columns = new StringBuilder(info.getKeyColumn() + " bigint " + (info.getKeyColumn().equals("id")
                ? mysql ? "AUTO_INCREMENT " : "GENERATED BY DEFAULT AS IDENTITY " : "") + "PRIMARY KEY");
        for (var field : info.getFieldList()) {
            Class<?> value = field.getPropertyType();
            String ddl = value == BigDecimal.class ? "decimal(18,2)" : value == LocalDateTime.class ? "timestamp"
                    : value == java.time.LocalDate.class ? "date" : value == Long.class ? "bigint"
                    : value == Integer.class || value == Boolean.class ? "int"
                    : Set.of("requestId", "requestKey").contains(field.getProperty()) ? "varchar(64)" : mysql ? "text" : "varchar(16000)";
            columns.append(", ").append(field.getColumn()).append(" ").append(ddl);
            if (field.getProperty().equals("deleted")) columns.append(" DEFAULT 0");
        }
        sql.execute("CREATE TABLE " + info.getTableName() + " (" + columns + ")");
    }
}

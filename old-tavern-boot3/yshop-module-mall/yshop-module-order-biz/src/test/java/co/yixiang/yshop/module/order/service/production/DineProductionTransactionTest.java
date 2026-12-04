package co.yixiang.yshop.module.order.service.production;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.app.production.ProductionRequest;
import co.yixiang.yshop.module.order.controller.app.production.ServingRequest;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineServingEventDO;
import co.yixiang.yshop.module.order.dal.mysql.production.DineServingEventMapper;
import co.yixiang.yshop.module.order.service.dineorder.DineBatchService;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.DineOrderBatchDO;
import org.springframework.test.util.ReflectionTestUtils;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.*;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineProductionDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorderstatus.StoreOrderStatusDO;
import co.yixiang.yshop.module.order.dal.mysql.production.DineProductionMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorderstatus.StoreOrderStatusMapper;
import co.yixiang.yshop.module.order.service.dineorder.DineOrderService;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.system.api.permission.PermissionApi;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.*;
import co.yixiang.yshop.module.order.dal.mysql.accounting.*;
import co.yixiang.yshop.module.order.service.accounting.DineProductionEventService;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DineProductionTransactionTest {
    private JdbcTemplate sql;
    private DineProductionService service;
    private DineOrderService dine;
    private SqlSessionTemplate template;
    private DineProductionEventService outputEvents;
    private DineBatchService batchService;
    private PermissionApi permissions;
    private DataSourceTransactionManager transactions;

    @BeforeEach void setup() throws Exception {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:production-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000;NON_KEYWORDS=NUMBER");
        sql = new JdbcTemplate(db);
        var config = new MybatisConfiguration();
        var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(db); factory.setConfiguration(config);
        var sessions = factory.getObject();
        config.addMapper(StoreOrderMapper.class); config.addMapper(StoreOrderCartInfoMapper.class);
        config.addMapper(StoreOrderStatusMapper.class); config.addMapper(DineProductionMapper.class);
        config.addMapper(DineItemSnapshotMapper.class); config.addMapper(DineProductionEventMapper.class);
        config.addMapper(DineReportingMapper.class); config.addMapper(DineServingEventMapper.class);
        template = new SqlSessionTemplate(sessions);
        transactions=new DataSourceTransactionManager(db);
        for (Class<?> type : List.of(StoreOrderDO.class, StoreOrderCartInfoDO.class, StoreOrderStatusDO.class, DineProductionDO.class,DineItemSnapshotDO.class,DineProductionEventDO.class,DineServingEventDO.class)) createTable(type);
        sql.update("INSERT INTO yshop_store_order (id,table_id,shop_id,dine_type,paid,order_state,state_version) VALUES (10,5,2,1,0,20,1)");
        sql.update("INSERT INTO yshop_store_order_cart_info (id,oid,product_id,spec,number) VALUES (100,10,8,'标准',3),(101,10,9,'标准',1)");
        sql.update("INSERT INTO yshop_dine_item_snapshot(item_id,product_id,spec,unit_name,unit_cost) VALUES(100,8,'标准','杯',0),(101,9,'标准','份',0)");
        sql.execute("CREATE TABLE yshop_store_product (id bigint PRIMARY KEY,shop_id bigint,deleted int DEFAULT 0)");
        sql.update("INSERT INTO yshop_store_product VALUES(88,2,0),(89,9,0)");
        dine = mock(DineOrderService.class);
        doAnswer(call -> {
            DineOrderStateReqVO req = call.getArgument(2);
            int changed = sql.update("UPDATE yshop_store_order SET order_state=?, state_version=state_version+1 WHERE id=? AND state_version=?",
                    req.getTargetState(), call.getArgument(0), req.getExpectedVersion());
            if (changed != 1) throw new ServiceException(409, "状态版本冲突");
            return null;
        }).when(dine).advanceState(anyLong(), anyLong(), any());
        permissions = mock(PermissionApi.class);
        when(permissions.hasAnyPermissions(anyLong(), any())).thenReturn(true);
        outputEvents=new DineProductionEventService(template.getMapper(DineProductionEventMapper.class),template.getMapper(DineItemSnapshotMapper.class),
                template.getMapper(StoreOrderCartInfoMapper.class),template.getMapper(DineProductionMapper.class),shop->new BusinessDayRule("06:00"));
        var target = new DineProductionService(template.getMapper(StoreOrderMapper.class), template.getMapper(StoreOrderCartInfoMapper.class),
                template.getMapper(DineProductionMapper.class), template.getMapper(StoreOrderStatusMapper.class),
                mock(TableRuntimeApi.class), dine, new ObjectMapper(), permissions,outputEvents);
        ReflectionTestUtils.setField(target, "servingEvents", template.getMapper(DineServingEventMapper.class));
        batchService = mock(DineBatchService.class);
        var batch = new DineOrderBatchDO(); batch.setId(20L); batch.setOrderId(10L); batch.setState(30);
        when(batchService.list(10L)).thenReturn(List.of(batch));
        doAnswer(call -> { sql.update("UPDATE yshop_store_order SET state_version=state_version+1 WHERE id=10"); return null; })
                .when(batchService).refresh(anyLong(), anyLong());
        ReflectionTestUtils.setField(target, "batches", batchService);
        var proxy = new ProxyFactory(target); proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(transactions, new AnnotationTransactionAttributeSource()));
        service = (DineProductionService) proxy.getProxy();
        login(2L);
    }

    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }

    @Test void partialServingIsAuditedIdempotentAndCannotExceedReady() {
        sql.update("UPDATE yshop_store_order SET dine_model=2 WHERE id=10");
        sql.update("UPDATE yshop_store_order_cart_info SET batch_id=20 WHERE id=100");
        sql.update("INSERT INTO yshop_dine_production(order_id,item_id,product_id,spec,making,ready,served) VALUES(10,100,8,'标准',0,1,0)");
        var req = new ServingRequest(); req.setItemId(100L); req.setQuantity(1); req.setExpectedVersion(version()); req.setRequestId("serve-001");
        service.serve(10L, 3L, req);
        service.serve(10L, 3L, req);
        assertEquals(1, number("SELECT served FROM yshop_dine_production WHERE item_id=100"));
        assertEquals(1, number("SELECT COUNT(*) FROM yshop_dine_serving_event WHERE operator_id=3 AND quantity=1"));
        assertNull(sql.queryForObject("SELECT served_time FROM yshop_store_order_cart_info WHERE id=100", LocalDateTime.class));
        var over = new ServingRequest(); over.setItemId(100L); over.setQuantity(1); over.setExpectedVersion(version()); over.setRequestId("serve-002");
        assertThrows(ServiceException.class, () -> service.serve(10L, 3L, over));
        assertEquals(1, number("SELECT COUNT(*) FROM yshop_dine_serving_event"));
        sql.update("UPDATE yshop_store_order SET order_state=70,paid=1 WHERE id=10");
        service.serve(10L, 3L, req);
        req.setQuantity(2);
        assertThrows(ServiceException.class, () -> service.serve(10L, 3L, req));
        assertEquals(1, number("SELECT COUNT(*) FROM yshop_dine_serving_event"));
    }

    @Test void concurrentServingWithSameVersionOnlyAcceptsOne() throws Exception {
        sql.update("UPDATE yshop_store_order SET dine_model=2 WHERE id=10");
        sql.update("UPDATE yshop_store_order_cart_info SET batch_id=20 WHERE id=100");
        sql.update("INSERT INTO yshop_dine_production(order_id,item_id,product_id,spec,making,ready,served) VALUES(10,100,8,'标准',0,1,0)");
        var first = new ServingRequest(); first.setItemId(100L); first.setQuantity(1); first.setExpectedVersion(version()); first.setRequestId("serve-concurrent-a");
        var second = new ServingRequest(); second.setItemId(100L); second.setQuantity(1); second.setExpectedVersion(version()); second.setRequestId("serve-concurrent-b");
        var gate = new CountDownLatch(1); var pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> a = () -> attemptServe(gate, first); Callable<Boolean> b = () -> attemptServe(gate, second);
            var fa = pool.submit(a); var fb = pool.submit(b); gate.countDown();
            assertNotEquals(fa.get(10, TimeUnit.SECONDS), fb.get(10, TimeUnit.SECONDS));
            assertEquals(1, number("SELECT served FROM yshop_dine_production WHERE item_id=100"));
            assertEquals(1, number("SELECT COUNT(*) FROM yshop_dine_serving_event"));
        } finally { pool.shutdownNow(); }
    }

    private boolean attemptServe(CountDownLatch gate, ServingRequest req) throws Exception {
        login(2L); gate.await();
        try { service.serve(10L, 3L, req); return true; }
        catch (ServiceException expected) { assertEquals(409, expected.getCode()); return false; }
        finally { SecurityContextHolder.clearContext(); }
    }

    @Test void servingFailureRollsBackQuantityAndEvent() {
        sql.update("UPDATE yshop_store_order SET dine_model=2 WHERE id=10");
        sql.update("UPDATE yshop_store_order_cart_info SET batch_id=20 WHERE id=100");
        sql.update("INSERT INTO yshop_dine_production(order_id,item_id,product_id,spec,making,ready,served) VALUES(10,100,8,'标准',0,1,0)");
        doThrow(new IllegalStateException("刷新失败")).when(batchService).refresh(anyLong(), anyLong());
        var req = new ServingRequest(); req.setItemId(100L); req.setQuantity(1); req.setExpectedVersion(version()); req.setRequestId("serve-rollback");
        assertThrows(IllegalStateException.class, () -> service.serve(10L, 3L, req));
        assertEquals(0, number("SELECT served FROM yshop_dine_production WHERE item_id=100"));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_serving_event"));
    }

    @Test void unknownServedHistoryIsRejectedWithoutChangingCounts() {
        sql.update("UPDATE yshop_store_order SET dine_model=2 WHERE id=10");
        sql.update("UPDATE yshop_store_order_cart_info SET batch_id=20 WHERE id=100");
        sql.update("INSERT INTO yshop_dine_production(order_id,item_id,product_id,spec,making,ready,served) VALUES(10,100,8,'标准',0,1,NULL)");
        var req = new ServingRequest(); req.setItemId(100L); req.setQuantity(1); req.setExpectedVersion(version()); req.setRequestId("serve-unknown");
        assertThrows(ServiceException.class, () -> service.serve(10L, 3L, req));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_serving_event"));
    }

    @Test void tabletBartenderDoesNotRequireBroadOrderQueryPermission() {
        when(permissions.hasAnyPermissions(3L, "order:dine-order:query-all")).thenReturn(false);
        when(permissions.hasAnyPermissions(3L, "order:dine-order:production")).thenReturn(true);
        var req = request(100, "START", 1, "tablet-bartender");
        service.produceFromTablet(10L, 3L, 2L, req);
        assertEquals(1, number("SELECT making FROM yshop_dine_production WHERE item_id=100"));
    }

    @Test void tabletDeviceMustMatchOrderShop() {
        var req = request(100, "START", 1, "tablet-wrong-shop");
        assertThrows(ServiceException.class, () -> service.produceFromTablet(10L, 3L, 99L, req));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_production"));
        assertEquals(0, number("SELECT COUNT(*) FROM yshop_dine_production_event"));
    }

    @Test void tabletRetryAfterSettlementUsesOriginalRequestWithoutNewOutput() {
        var start = request(100, "START", 1, "tablet-start");
        service.produceFromTablet(10L, 3L, 2L, start);
        var ready = request(100, "READY", 1, "tablet-ready");
        service.produceFromTablet(10L, 3L, 2L, ready);
        sql.update("UPDATE yshop_store_order SET order_state=70, paid=1 WHERE id=10");
        service.produceFromTablet(10L, 3L, 2L, ready);
        assertEquals(1, number("SELECT SUM(quantity) FROM yshop_dine_production_event"));
    }

    @Test void batchesAndRetries_shouldKeepOtherItemsPendingAndAdvanceOnlyAfterAllReady() {
        ProductionRequest first = request(100, "START", 2, "start-a");
        service.produce(10L, 3L, first);
        assertEquals(30, number("SELECT order_state FROM yshop_store_order WHERE id=10"));
        assertEquals(0, number("SELECT making FROM yshop_dine_production WHERE item_id=101"));
        service.produce(10L, 3L, first);
        assertEquals(2, number("SELECT making FROM yshop_dine_production WHERE item_id=100"));
        service.produce(10L, 3L, request(100, "READY", 1, "ready-a"));
        assertEquals(1, number("SELECT ready FROM yshop_dine_production WHERE item_id=100"));
        assertEquals(30, number("SELECT order_state FROM yshop_store_order WHERE id=10"));
        service.produce(10L, 3L, request(100, "START", 1, "start-b"));
        service.produce(10L, 3L, request(100, "READY", 2, "ready-b"));
        service.produce(10L, 3L, request(101, "START", 1, "start-c"));
        service.produce(10L, 3L, request(101, "READY", 1, "ready-c"));
        assertEquals(40, number("SELECT order_state FROM yshop_store_order WHERE id=10"));
        assertEquals(3L, sql.queryForObject("SELECT maker_id FROM yshop_store_order_cart_info WHERE id=100", Long.class));
    }

    @Test void downstreamFailure_shouldRollbackCountsVersionAndAuditTogether() {
        doThrow(new IllegalStateException("模拟状态推进失败")).when(dine).advanceState(anyLong(), anyLong(), any());
        assertThrows(IllegalStateException.class, () -> service.produce(10L, 3L, request(100, "START", 1, "rollback")));
        assertEquals(0, number("SELECT count(*) FROM yshop_dine_production"));
        assertEquals(0, number("SELECT count(*) FROM yshop_store_order_status"));
        assertEquals(1, version());
    }

    @Test void outputInsertFailureRollsBackReadyCountsAndVersion() {
        service.produce(10L,3L,request(100,"START",3,"start-before-failure"));int before=version();
        sql.execute("ALTER TABLE yshop_dine_production_event ADD CONSTRAINT reject_ready CHECK(quantity<>1)");
        assertThrows(RuntimeException.class,()->service.produce(10L,3L,request(100,"READY",1,"failed-output")));
        assertEquals(0,number("SELECT ready FROM yshop_dine_production WHERE item_id=100"));assertEquals(3,number("SELECT making FROM yshop_dine_production WHERE item_id=100"));
        assertEquals(before,version());assertEquals(0,number("SELECT COUNT(*) FROM yshop_dine_production_event"));
    }

    @Test void twoMakersShareOneLineAndRetryDoesNotDuplicateOutput() {
        sql.update("UPDATE yshop_store_order_cart_info SET number=10 WHERE id=100");
        service.produce(10L,3L,request(100,"START",10,"start-ten"));service.produce(10L,3L,request(100,"READY",3,"first-three"));
        var second=request(100,"READY",7,"last-seven");
        var user=new LoginUser().setId(8L).setUserType(2).setShopId(2L);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user,null,List.of()));
        service.produce(10L,8L,second);service.produce(10L,8L,second);
        assertEquals(3,number("SELECT SUM(quantity) FROM yshop_dine_production_event WHERE maker_id=3"));assertEquals(7,number("SELECT SUM(quantity) FROM yshop_dine_production_event WHERE maker_id=8"));
        assertEquals(2,number("SELECT COUNT(*) FROM yshop_dine_production_event"));
    }

    @Test void legacyWholeOrderReadyAddsOnlyUnfinishedOutput() {
        service.produce(10L,3L,request(100,"START",3,"partial-start"));service.produce(10L,3L,request(100,"READY",1,"partial-ready"));
        var req=new DineOrderStateReqVO();req.setTargetState(40);req.setExpectedVersion(version());req.setRequestId("legacy-ready");
        legacyService().advanceState(10L,8L,req);
        assertEquals(1,number("SELECT SUM(quantity) FROM yshop_dine_production_event WHERE item_id=100 AND maker_id=3"));
        assertEquals(2,number("SELECT SUM(quantity) FROM yshop_dine_production_event WHERE item_id=100 AND maker_id=8"));assertEquals(40,number("SELECT order_state FROM yshop_store_order WHERE id=10"));
    }

    @Test void legacyReadyEventFailureRollsBackWholeOrderState() {
        service.produce(10L,3L,request(100,"START",3,"partial-start"));service.produce(10L,3L,request(100,"READY",1,"partial-ready"));int before=version();
        sql.execute("ALTER TABLE yshop_dine_production_event ADD CONSTRAINT reject_bulk CHECK(quantity<>2)");
        var req=new DineOrderStateReqVO();req.setTargetState(40);req.setExpectedVersion(before);req.setRequestId("failed-legacy");
        assertThrows(RuntimeException.class,()->legacyService().advanceState(10L,8L,req));assertEquals(30,number("SELECT order_state FROM yshop_store_order WHERE id=10"));
        assertEquals(before,version());assertEquals(1,number("SELECT COUNT(*) FROM yshop_dine_production_event"));
    }

    private DineOrderService legacyService() {
        var target=spy(new co.yixiang.yshop.module.order.service.dineorder.DineOrderServiceImpl());
        org.springframework.test.util.ReflectionTestUtils.setField(target,"storeOrderMapper",template.getMapper(StoreOrderMapper.class));
        org.springframework.test.util.ReflectionTestUtils.setField(target,"cartInfoMapper",template.getMapper(StoreOrderCartInfoMapper.class));
        org.springframework.test.util.ReflectionTestUtils.setField(target,"outputEvents",outputEvents);
        org.springframework.test.util.ReflectionTestUtils.setField(target,"tableRuntimeApi",mock(TableRuntimeApi.class));
        org.springframework.test.util.ReflectionTestUtils.setField(target,"orderStatusService",mock(co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(target,"operationReminders",mock(co.yixiang.yshop.module.store.api.reminder.OperationReminderApi.class));
        doNothing().when(target).publishOrderSync(anyLong());var proxy=new ProxyFactory(target);proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(transactions,new AnnotationTransactionAttributeSource()));return (DineOrderService)proxy.getProxy();
    }

    @Test void splitMovesPendingThenMakingThenReadyWithoutDuplicatingWages() {
        Long target=splitQuantity(8);
        long moved=sql.queryForObject("SELECT id FROM yshop_store_order_cart_info WHERE oid=?",Long.class,target);
        assertEquals(2,number("SELECT number FROM yshop_store_order_cart_info WHERE id=100"));
        assertEquals(2,number("SELECT ready FROM yshop_dine_production WHERE item_id=100"));
        assertEquals(3,number("SELECT making FROM yshop_dine_production WHERE item_id="+moved));
        assertEquals(2,number("SELECT ready FROM yshop_dine_production WHERE item_id="+moved));
        assertEquals(2,number("SELECT inherited_output FROM yshop_dine_item_snapshot WHERE item_id="+moved));
        assertEquals(new BigDecimal("12.00"),sql.queryForObject("SELECT unit_cost FROM yshop_dine_item_snapshot WHERE item_id=?",BigDecimal.class,moved));
        assertEquals(40,number("SELECT order_state FROM yshop_store_order WHERE id=10"));
        var start=request(moved,"START",3,"split-start");start.setExpectedVersion(number("SELECT state_version FROM yshop_store_order WHERE id="+target));service.produce(target,8L,start);
        var ready=request(moved,"READY",6,"split-ready");ready.setExpectedVersion(number("SELECT state_version FROM yshop_store_order WHERE id="+target));service.produce(target,8L,ready);
        assertEquals(10,number("SELECT SUM(quantity) FROM yshop_dine_production_event"));
        assertEquals(4,number("SELECT SUM(quantity) FROM yshop_dine_production_event WHERE maker_id=3"));
        assertEquals(6,number("SELECT SUM(quantity) FROM yshop_dine_production_event WHERE maker_id=8"));
        assertEquals(0,template.getMapper(DineReportingMapper.class).legacyQuantity(2L,LocalDateTime.now().minusDays(1),LocalDateTime.now().plusDays(1)));
    }

    @Test void smallSplitTakesOnlyPendingPortionAndKeepsOriginalProgress() {
        Long target=splitQuantity(2);
        assertEquals(4,number("SELECT ready FROM yshop_dine_production WHERE item_id=100"));
        assertEquals(3,number("SELECT making FROM yshop_dine_production WHERE item_id=100"));
        assertEquals(0,number("SELECT ready FROM yshop_dine_production WHERE order_id="+target));
        assertEquals(0,number("SELECT making FROM yshop_dine_production WHERE order_id="+target));
        assertEquals(4,number("SELECT SUM(quantity) FROM yshop_dine_production_event"));
    }

    @Test void splitMovesExplicitServedQuantityWithoutCopyingLaborOrServingEvents() {
        sql.update("UPDATE yshop_store_order SET dine_model=2,order_state=40 WHERE id=10");
        sql.update("UPDATE yshop_store_order_cart_info SET number=3,batch_id=20,served_time=NULL WHERE id=100");
        sql.update("INSERT INTO yshop_store_order_cart_info (id,oid,order_id,batch_id,product_id,spec,number,price) VALUES (102,11,'target',21,8,'标准',1,10)");
        sql.update("INSERT INTO yshop_dine_item_snapshot(item_id,product_id,spec,unit_name,unit_cost) VALUES(102,8,'标准','杯',0)");
        sql.update("INSERT INTO yshop_dine_production(order_id,item_id,product_id,spec,making,ready,served) VALUES(10,100,8,'标准',0,3,2)");
        sql.update("INSERT INTO yshop_dine_serving_event(id,order_id,batch_id,item_id,product_id,spec,quantity,operator_id,request_id,request_hash) VALUES(1,10,20,100,8,'标准',2,7,'served-before','hash')");
        outputEvents.recordReady(template.getMapper(StoreOrderMapper.class).selectById(10L),
                template.getMapper(StoreOrderCartInfoMapper.class).selectById(100L),3L,3,"ready-before-split");
        var transfer=new co.yixiang.yshop.module.order.service.accounting.DineProductionTransferService(
                template.getMapper(DineProductionMapper.class),template.getMapper(StoreOrderCartInfoMapper.class),
                template.getMapper(DineItemSnapshotMapper.class),template.getMapper(DineProductionEventMapper.class));

        transfer.split(template.getMapper(StoreOrderMapper.class).selectById(10L),
                template.getMapper(StoreOrderCartInfoMapper.class).selectById(100L),
                template.getMapper(StoreOrderCartInfoMapper.class).selectById(102L),1);

        assertEquals(1,number("SELECT served FROM yshop_dine_production WHERE item_id=100"));
        assertEquals(1,number("SELECT served FROM yshop_dine_production WHERE item_id=102"));
        assertEquals(2,number("SELECT ready FROM yshop_dine_production WHERE item_id=100"));
        assertEquals(1,number("SELECT ready FROM yshop_dine_production WHERE item_id=102"));
        assertEquals(1,number("SELECT COUNT(*) FROM yshop_dine_serving_event"));
        assertEquals(3,number("SELECT SUM(quantity) FROM yshop_dine_production_event"));
    }

    private Long splitQuantity(int quantity) {
        sql.update("UPDATE yshop_store_order SET order_state=30,total_num=10,total_price=100,pay_price=100,payable_amount=100 WHERE id=10");
        sql.update("UPDATE yshop_store_order_cart_info SET number=10,price=10 WHERE id=100");sql.update("UPDATE yshop_store_order_cart_info SET number=0 WHERE id=101");
        sql.update("UPDATE yshop_dine_item_snapshot SET unit_cost=12 WHERE item_id=100");
        sql.update("INSERT INTO yshop_dine_production(order_id,item_id,product_id,spec,making,ready) VALUES(10,100,8,'标准',3,4)");
        outputEvents.recordReady(template.getMapper(StoreOrderMapper.class).selectById(10L),template.getMapper(StoreOrderCartInfoMapper.class).selectById(100L),3L,4,"before-split");
        var facts=new co.yixiang.yshop.module.order.service.accounting.DineItemSnapshotService(template.getMapper(DineItemSnapshotMapper.class),template.getMapper(StoreOrderCartInfoMapper.class),mock(co.yixiang.yshop.module.product.api.accounting.ProductAccountingApi.class));
        var transfer=new co.yixiang.yshop.module.order.service.accounting.DineProductionTransferService(template.getMapper(DineProductionMapper.class),template.getMapper(StoreOrderCartInfoMapper.class),template.getMapper(DineItemSnapshotMapper.class),template.getMapper(DineProductionEventMapper.class));
        var tables=new co.yixiang.yshop.module.order.service.dineorder.TableOperationService(mock(TableRuntimeApi.class),template.getMapper(StoreOrderMapper.class),template.getMapper(StoreOrderCartInfoMapper.class),mock(co.yixiang.yshop.module.order.dal.mysql.storeorder.TableOperationMapper.class),dine,facts,transfer,mock(co.yixiang.yshop.module.order.service.attribution.CustomerAttributionService.class));
        var allocation=new co.yixiang.yshop.module.order.controller.admin.dineorder.vo.TableOperationReqVO.Allocation();allocation.setItemId(100L);allocation.setQuantity(quantity);
        return new org.springframework.transaction.support.TransactionTemplate(transactions).execute(status->org.springframework.test.util.ReflectionTestUtils.invokeMethod(tables,"split",template.getMapper(StoreOrderMapper.class).selectById(10L),new TableRuntimeApi.TableState(6L,2L,"B01",0,null,null),List.of(allocation),8L));
    }

    @Test void concurrentDifferentRequestsWithSameVersion_shouldAcceptOnlyOne() throws Exception {
        ProductionRequest a = request(100, "START", 1, "concurrent-a");
        ProductionRequest b = request(100, "START", 1, "concurrent-b");
        var pool = Executors.newFixedThreadPool(2);
        var gate = new CountDownLatch(1);
        try {
            Callable<Boolean> one = () -> attempt(gate, a);
            Callable<Boolean> two = () -> attempt(gate, b);
            var first = pool.submit(one); var second = pool.submit(two); gate.countDown();
            int successes = (first.get(10, TimeUnit.SECONDS) ? 1 : 0) + (second.get(10, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, successes);
            assertEquals(1, number("SELECT making FROM yshop_dine_production WHERE item_id=100"));
        } finally { pool.shutdownNow(); }
    }

    @Test void reusedRequestForDifferentPayloadOrForeignShop_shouldBeRejected() {
        ProductionRequest req = request(100, "START", 1, "same-id");
        service.produce(10L, 3L, req);
        req.setQuantity(2);
        assertThrows(ServiceException.class, () -> service.produce(10L, 3L, req));
        login(9L);
        assertThrows(ServiceException.class, () -> service.progress(10L));
    }

    @Test void adjustmentRejectsStaleVersionAndWrongTableBeforeChangingAnything() {
        var req = new co.yixiang.yshop.module.order.controller.app.production.ItemAdjustmentRequest();
        req.setItemId(100L); req.setOp("REMARK"); req.setRemark("少冰"); req.setRequestId("adjust-stale");
        req.setExpectedTableId(5L); req.setExpectedVersion(0);
        assertThrows(ServiceException.class, () -> service.adjust(10L, 3L, req));
        req.setExpectedVersion(1); req.setExpectedTableId(6L);
        assertThrows(ServiceException.class, () -> service.adjust(10L, 3L, req));
        verify(dine, never()).operateItem(anyLong(), anyLong(), any());
    }

    @Test void adjustmentAppliesDirectlyAndOriginalRequestReplaysAfterSettlement() {
        doAnswer(call -> {
            sql.update("UPDATE yshop_store_order_cart_info SET cart_info='少冰' WHERE id=100");
            sql.update("UPDATE yshop_store_order SET state_version=state_version+1 WHERE id=10");
            return null;
        }).when(dine).operateItem(anyLong(), anyLong(), any());
        var req = new co.yixiang.yshop.module.order.controller.app.production.ItemAdjustmentRequest();
        req.setItemId(100L); req.setOp("REMARK"); req.setRemark("少冰"); req.setRequestId("adjust-direct");
        req.setExpectedTableId(5L); req.setExpectedVersion(1);
        service.adjust(10L, 3L, req);
        assertEquals("少冰", sql.queryForObject("SELECT cart_info FROM yshop_store_order_cart_info WHERE id=100", String.class));
        assertEquals(20, number("SELECT order_state FROM yshop_store_order WHERE id=10"));
        sql.update("UPDATE yshop_store_order SET order_state=70,paid=1 WHERE id=10");
        service.adjust(10L, 3L, req);
        verify(dine, times(1)).operateItem(anyLong(), anyLong(), any());
        req.setRemark("多冰");
        assertThrows(ServiceException.class, () -> service.adjust(10L, 3L, req));
    }

    @Test void exchangeAfterServing_shouldResetOnlyChangedItemAndReopenProduction() {
        sql.update("UPDATE yshop_store_order SET order_state=50 WHERE id=10");
        doAnswer(call -> {
            sql.update("UPDATE yshop_store_order_cart_info SET product_id=88 WHERE id=100");
            sql.update("UPDATE yshop_store_order SET state_version=state_version+1 WHERE id=10");
            return null;
        }).when(dine).operateItem(anyLong(), anyLong(), any());
        var req = new DineOrderItemOpReqVO(); req.setItemId(100L); req.setOp("EXCHANGE"); req.setReason("换酒"); req.setRequestId("exchange"); req.setNewProductId(88L);
        service.operate(10L, 3L, req);
        assertEquals(30, number("SELECT order_state FROM yshop_store_order WHERE id=10"));
        assertEquals(0, number("SELECT ready FROM yshop_dine_production WHERE item_id=100"));
        assertEquals(1, number("SELECT ready FROM yshop_dine_production WHERE item_id=101"));
        assertNull(sql.queryForObject("SELECT maker_id FROM yshop_store_order_cart_info WHERE id=100", Long.class));
    }

    @Test void giftAfterReady_shouldCreatePendingCupAndPreserveCompletedCups() {
        sql.update("UPDATE yshop_store_order SET order_state=40 WHERE id=10");
        doAnswer(call -> {
            sql.update("INSERT INTO yshop_store_order_cart_info (id,oid,product_id,spec,number) VALUES (102,10,8,'标准',1)");
            sql.update("UPDATE yshop_store_order SET state_version=state_version+1 WHERE id=10");
            return null;
        }).when(dine).operateItem(anyLong(), anyLong(), any());
        var req = new DineOrderItemOpReqVO(); req.setItemId(100L); req.setOp("GIFT"); req.setReason("赠饮"); req.setRequestId("gift");
        service.operate(10L, 3L, req);
        assertEquals(30, number("SELECT order_state FROM yshop_store_order WHERE id=10"));
        assertEquals(0, number("SELECT ready FROM yshop_dine_production WHERE item_id=102"));
        assertEquals(3, number("SELECT ready FROM yshop_dine_production WHERE item_id=100"));
        service.operate(10L, 3L, req);
        assertEquals(3, number("SELECT count(*) FROM yshop_store_order_cart_info"));
    }

    @Test void refundLastUnfinishedItem_shouldFinishRemainingProduction() {
        sql.update("UPDATE yshop_store_order SET order_state=30 WHERE id=10");
        sql.update("INSERT INTO yshop_dine_production (order_id,item_id,product_id,spec,making,ready) VALUES(10,100,8,'标准',0,0),(10,101,9,'标准',0,1)");
        doAnswer(call -> {
            sql.update("UPDATE yshop_store_order_cart_info SET number=0 WHERE id=100");
            sql.update("UPDATE yshop_store_order SET state_version=state_version+1 WHERE id=10");
            return null;
        }).when(dine).operateItem(anyLong(), anyLong(), any());
        var req = new DineOrderItemOpReqVO(); req.setItemId(100L); req.setOp("REFUND"); req.setReason("退单"); req.setRequestId("refund");
        service.operate(10L, 3L, req);
        assertEquals(40, number("SELECT order_state FROM yshop_store_order WHERE id=10"));
        assertEquals(1, service.progress(10L).size());
    }

    @Test void exchangeToForeignShop_shouldFailBeforeAnyStockOrAmountMutation() {
        var req = new DineOrderItemOpReqVO(); req.setItemId(100L); req.setOp("EXCHANGE"); req.setReason("换酒"); req.setRequestId("foreign-product"); req.setNewProductId(89L);
        assertThrows(ServiceException.class, () -> service.operate(10L, 3L, req));
        verify(dine, never()).operateItem(anyLong(), anyLong(), any());
        assertEquals(0, number("SELECT count(*) FROM yshop_dine_production"));
    }

    private boolean attempt(CountDownLatch gate, ProductionRequest req) throws Exception {
        login(2L); gate.await();
        try { service.produce(10L, 3L, req); return true; }
        catch (ServiceException expected) { assertEquals(409, expected.getCode()); return false; }
        finally { SecurityContextHolder.clearContext(); }
    }

    private void login(Long shop) {
        var user = new LoginUser(); user.setId(3L); user.setUserType(2); user.setShopId(shop);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
    private ProductionRequest request(long item, String action, int quantity, String id) {
        var req = new ProductionRequest(); req.setItemId(item); req.setAction(action); req.setQuantity(quantity);
        req.setExpectedVersion(version()); req.setRequestId(id); return req;
    }
    private int version() { return number("SELECT state_version FROM yshop_store_order WHERE id=10"); }
    private int number(String query) { return sql.queryForObject(query, Integer.class); }

    private void createTable(Class<?> type) {
        var info = TableInfoHelper.getTableInfo(type);
        var columns = new StringBuilder(info.getKeyColumn()+" bigint "+(info.getKeyColumn().equals("id")?"GENERATED BY DEFAULT AS IDENTITY ":"")+"PRIMARY KEY");
        for (var field : info.getFieldList()) {
            Class<?> value = field.getPropertyType();
            String ddl = value == BigDecimal.class ? "decimal(18,2)" : value == LocalDateTime.class ? "timestamp" : value == java.time.LocalDate.class ? "date"
                    : value == Long.class ? "bigint" : value == Integer.class || value == Boolean.class ? "int" : "varchar(4096)";
            columns.append(", ").append(field.getColumn()).append(" ").append(ddl);
            if (field.getProperty().equals("deleted")) columns.append(" DEFAULT 0");
        }
        sql.execute("CREATE TABLE " + info.getTableName() + " (" + columns + ")");
        if (type == DineProductionDO.class) sql.execute("CREATE UNIQUE INDEX uk_item ON yshop_dine_production (item_id)");
    }
}

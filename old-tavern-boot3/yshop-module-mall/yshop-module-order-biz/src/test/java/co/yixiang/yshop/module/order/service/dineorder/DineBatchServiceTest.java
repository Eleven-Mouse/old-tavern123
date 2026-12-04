package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.dal.dataobject.storeorder.*;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineProductionDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorderstatus.StoreOrderStatusDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorderstatus.StoreOrderStatusMapper;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderStateReqVO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.*;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.dal.mysql.production.DineProductionMapper;
import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import co.yixiang.yshop.module.order.service.accounting.DineItemSnapshotService;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import co.yixiang.yshop.module.member.api.benefit.*;
import co.yixiang.yshop.module.member.api.user.MemberUserApi;
import co.yixiang.yshop.module.product.api.stock.OfflineOrderStockApi;
import co.yixiang.yshop.module.product.service.storeproduct.AppStoreProductService;
import co.yixiang.yshop.module.product.service.storeproductattrvalue.StoreProductAttrValueService;
import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.dal.dataobject.storeproductattrvalue.StoreProductAttrValueDO;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.store.service.table.TableService;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;
import co.yixiang.yshop.module.coupon.service.couponuser.AppCouponUserService;
import com.baomidou.mybatisplus.core.*;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DineBatchServiceTest {
    JdbcTemplate sql;
    DineBatchService service;
    TableRuntimeApi tables;
    DineBatchRequestService requests;
    StoreOrderMapper orders;
    StoreOrderCartInfoMapper items;
    DineOrderBatchMapper batchMapper;
    MemberUserApi members;
    MemberLevelBenefitApi levels;
    AppStoreProductService products;
    MemberBatchGiftApi giftApi;
    MemberGiftQueryApi giftQuery;
    AppCouponUserService couponApi;

    @BeforeEach void setup() throws Exception {
        javax.sql.DataSource database;
        if (Boolean.getBoolean("codex.batch.mysql")) {
            database = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                    "jdbc:mysql://127.0.0.1:33375/codex_dine_batch_service_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai", "root", "");
        } else {
            var memory = new JdbcDataSource(); memory.setURL("jdbc:h2:mem:batch-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000"); database = memory;
        }
        sql = new JdbcTemplate(database);
        if (Boolean.getBoolean("codex.batch.mysql")) {
            assertEquals("codex_dine_batch_service_test", sql.queryForObject("SELECT DATABASE()", String.class));
            assertEquals(33375, sql.queryForObject("SELECT @@port", Integer.class));
            assertTrue(sql.queryForObject("SELECT @@datadir", String.class).replace('\\','/').endsWith("/tmp/order-batch-check/mysql-data/"));
            for (String table : List.of("yshop_dine_production", "yshop_store_order_cart_info", "yshop_dine_order_batch", "yshop_store_order_status", "yshop_store_order", "test_table_lock")) sql.execute("DROP TABLE IF EXISTS " + table);
        }
        var config = new MybatisConfiguration();
        var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(database); factory.setConfiguration(config);
        var sf = factory.getObject();
        for (var mapper : new Class<?>[]{StoreOrderMapper.class, StoreOrderCartInfoMapper.class, DineOrderBatchMapper.class, DineProductionMapper.class, KitchenPrintTaskMapper.class, StoreOrderStatusMapper.class}) config.addMapper(mapper);
        var session = new SqlSessionTemplate(sf);
        for (var type : new Class<?>[]{StoreOrderDO.class, StoreOrderCartInfoDO.class, DineOrderBatchDO.class, DineProductionDO.class, StoreOrderStatusDO.class}) createTable(type);
        if (!Boolean.getBoolean("codex.batch.mysql")) {
            createTable(KitchenPrintTaskDO.class);
            sql.execute("CREATE UNIQUE INDEX uk_print_original ON yshop_kitchen_print_task(original_batch_id)");
            sql.execute("CREATE UNIQUE INDEX uk_print_request ON yshop_kitchen_print_task(request_id)");
        }
        sql.execute("CREATE TABLE test_table_lock(id bigint PRIMARY KEY)"); sql.update("INSERT INTO test_table_lock VALUES(5)");
        if (!Boolean.getBoolean("codex.batch.mysql")) {
            sql.execute("CREATE UNIQUE INDEX uk_batch_request ON yshop_dine_order_batch(request_id)");
            sql.execute("CREATE UNIQUE INDEX uk_batch_no ON yshop_dine_order_batch(order_id,batch_no)");
        }
        orders = session.getMapper(StoreOrderMapper.class); items = session.getMapper(StoreOrderCartInfoMapper.class);
        var target = new DineBatchService();
        set(target,"kitchenPrintTasks",new KitchenPrintTaskService(session.getMapper(KitchenPrintTaskMapper.class)));
        set(target,"orders",orders); set(target,"items",items); set(target,"batches",batchMapper=session.getMapper(DineOrderBatchMapper.class));
        set(target,"production",session.getMapper(DineProductionMapper.class));
        tables = mock(TableRuntimeApi.class);
        when(tables.lockTables(anyList())).thenAnswer(call -> { sql.queryForObject("SELECT id FROM test_table_lock WHERE id=5 FOR UPDATE",Long.class); return List.of(); });
        when(tables.lockTableGroup(anyLong())).thenAnswer(call ->
                tables.lockTables(java.util.Collections.singletonList(call.getArgument(0, Long.class))));
        when(tables.resolvePrimaryTableId(anyLong())).thenAnswer(call -> call.getArgument(0));
        doAnswer(call -> { sql.update("UPDATE yshop_store_order SET table_session_id=100 WHERE table_id=5"); return null; }).when(tables).refresh(anyLong(),anyBoolean());
        doAnswer(call -> { if (!"valid".equals(call.getArgument(1))) throw new IllegalArgumentException("invalid table token"); return null; }).when(tables).validateAccess(anyLong(),anyString());
        set(target,"tables",tables);
        set(target,"sessions",mock(co.yixiang.yshop.module.store.service.table.AppTableService.class));
        var table = new TableDO(); table.setId(5L); table.setShopId(1L); table.setTableCode("A05");
        var tableService = mock(TableService.class); when(tableService.validateForOrder(5L,1L)).thenReturn(table); set(target,"tableService",tableService);
        var shops = mock(co.yixiang.yshop.module.store.service.storeshop.AppStoreShopService.class);
        var shop = new co.yixiang.yshop.module.store.dal.dataobject.storeshop.StoreShopDO(); shop.setName("旧约酒馆");
        when(shops.getById(1L)).thenReturn(shop); set(target,"shops",shops);
        products = mock(AppStoreProductService.class); var product = new StoreProductDO(); product.setId(8L); product.setShopId(1); product.setStoreName("测试酒水");
        when(products.getById(8L)).thenReturn(product); set(target,"products",products);
        var prices = mock(StoreProductAttrValueService.class); var price = new StoreProductAttrValueDO(); price.setPrice(new BigDecimal("12.00"));
        when(prices.getOne(any())).thenReturn(price); set(target,"prices",prices);
        var stock = mock(OfflineOrderStockApi.class); when(stock.lockAndValidate(anyList())).thenReturn(List.of()); set(target,"stock",stock);
        set(target,"members",members=mock(MemberUserApi.class)); set(target,"levels",levels=mock(MemberLevelBenefitApi.class));
        var gifts = mock(MemberBatchGiftApi.class); giftApi = gifts; when(gifts.consume(anyLong(),anyLong(),anyLong(),any())).thenReturn(BigDecimal.ZERO);
        when(gifts.retain(anyLong(),anyLong(),anyLong(),any(),anyLong())).thenReturn(BigDecimal.ZERO); set(target,"gifts",gifts); set(target,"giftQuery",giftQuery=mock(MemberGiftQueryApi.class));
        set(target,"coupons",couponApi=mock(AppCouponUserService.class)); set(target,"accounting",mock(DineItemSnapshotService.class));
        set(target,"attribution",mock(co.yixiang.yshop.module.order.service.attribution.CustomerAttributionService.class));
        set(target,"logs",mock(StoreOrderStatusService.class)); set(target,"json",new ObjectMapper()); set(target,"dine",mock(DineOrderService.class));
        var proxy = new ProxyFactory(target); proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(database),new AnnotationTransactionAttributeSource()));
        service = (DineBatchService) proxy.getProxy();
        var requestTarget = new DineBatchRequestService(orders, session.getMapper(StoreOrderStatusMapper.class), tables, service, new ObjectMapper());
        var requestProxy = new ProxyFactory(requestTarget); requestProxy.setProxyTargetClass(true);
        requestProxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(database), new AnnotationTransactionAttributeSource()));
        requests = (DineBatchRequestService) requestProxy.getProxy();
    }
    void set(Object target,String field,Object value) { ReflectionTestUtils.setField(target,field,value); }
    String readSql(String name) throws Exception {
        var file = java.nio.file.Path.of("sql", name);
        if (!java.nio.file.Files.exists(file)) file = java.nio.file.Path.of("..", "..", "sql", name);
        return java.nio.file.Files.readString(file);
    }
    void createTable(Class<?> type) throws Exception {
        if (Boolean.getBoolean("codex.batch.mysql") && (type == StoreOrderDO.class || type == StoreOrderCartInfoDO.class || type == DineOrderBatchDO.class)) {
            if (type == DineOrderBatchDO.class) {
                String ddl = readSql("20261025-dine-order-batches.sql");
                var match = java.util.regex.Pattern.compile("CREATE TABLE IF NOT EXISTS yshop_dine_order_batch \\(.*?\\) ENGINE=.*?;", java.util.regex.Pattern.DOTALL).matcher(ddl);
                assertTrue(match.find()); sql.execute(match.group()); return;
            }
            String name = TableInfoHelper.getTableInfo(type).getTableName();
            String source = readSql("yixiang-drink-open-full.sql");
            var matcher = java.util.regex.Pattern.compile("CREATE TABLE `" + name + "` \\(.*?\\) ENGINE=.*?;", java.util.regex.Pattern.DOTALL).matcher(source);
            assertTrue(matcher.find()); sql.execute(matcher.group());
            if (type == StoreOrderDO.class) {
                sql.execute("ALTER TABLE yshop_store_order ADD COLUMN dine_model int");
                sql.execute("ALTER TABLE yshop_store_order ADD COLUMN active_dine_session varchar(100) GENERATED ALWAYS AS (CASE WHEN dine_model=2 AND paid=0 AND order_state BETWEEN 10 AND 60 AND deleted=0 THEN CONCAT(shop_id,':',table_session_id) ELSE NULL END) STORED, ADD UNIQUE INDEX uk_active_dine_session(active_dine_session)");
            } else sql.execute("ALTER TABLE yshop_store_order_cart_info ADD COLUMN batch_id bigint, ADD COLUMN served_time datetime");
            return;
        }
        var info=TableInfoHelper.getTableInfo(type); var ddl=new StringBuilder(Boolean.getBoolean("codex.batch.mysql") ? "id bigint AUTO_INCREMENT PRIMARY KEY" : "id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY");
        for(var field:info.getFieldList()) {
            var t=field.getPropertyType(); String column=t==BigDecimal.class?"decimal(18,6)":t==LocalDateTime.class?"timestamp":t==java.time.LocalDate.class?"date":t==Long.class?"bigint":t==Integer.class||t==Boolean.class?"int":Boolean.getBoolean("codex.batch.mysql")?"varchar(200)":"varchar(4096)";
            ddl.append(", ").append(field.getColumn()).append(" ").append(column);
            if(field.getProperty().equals("deleted")) ddl.append(" DEFAULT 0");
            if(field.getProperty().equals("cost") || field.getProperty().equals("createTime") && type == StoreOrderDO.class) ddl.append(" NOT NULL");
        }
        sql.execute("CREATE TABLE " + info.getTableName() + "(" + ddl + ")");
    }
    AppOrderParam request(String key) {
        var req=new AppOrderParam();req.setRequestId(key);req.setTableId(5L);req.setShopId("1");req.setTableSessionToken("valid");
        req.setProductId(List.of("8"));req.setNumber(List.of("2"));req.setSpec(List.of("标准"));req.setItemRemark(List.of("少冰"));return req;
    }
    Map<String,Object> send(String key) { return service.submit(0L,0L,"guest",request(key),null); }
    @Test void successfulSubmissionReplaysAfterMergeClosesTokenWithoutNewWrite() {
        var first = send("before-merge-request");
        sql.update("INSERT INTO yshop_store_order(id,order_id,table_id,cost,create_time) VALUES(900000,'MERGED-TARGET',7,0,CURRENT_TIMESTAMP)");
        sql.update("UPDATE yshop_dine_order_batch SET order_id=900000");
        doThrow(new IllegalArgumentException("原桌会话已关闭")).when(tables).validateAccess(5L, "valid");
        var replay = send("before-merge-request");
        assertEquals("MERGED-TARGET", replay.get("orderId"));
        assertEquals(first.get("batchId"), replay.get("batchId"));
        assertThrows(RuntimeException.class, () -> send("after-merge-new-request"));
        assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_order_batch", Integer.class));
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order", Integer.class));
    }
    @Test void submissionAutomaticallyAcceptsWithoutProducingCupsAndReplaysOnce() {
        var first = send("automatic-guest-order");
        assertEquals(first, send("automatic-guest-order"));
        assertEquals(20, sql.queryForObject("SELECT order_state FROM yshop_store_order", Integer.class));
        assertEquals(20, sql.queryForObject("SELECT state FROM yshop_dine_order_batch", Integer.class));
        assertEquals(0, sql.queryForObject("SELECT making + ready + served FROM yshop_dine_production", Integer.class));
        verify(products, times(1)).decProductStock(2, 8L, "标准", 0L, "");
    }
    @Test void newBatchStartsWithKnownZeroServedWithoutRewritingUnknownHistory() {
        send("serving-first-order");
        assertEquals(0, sql.queryForObject("SELECT served FROM yshop_dine_production", Integer.class));
        sql.update("UPDATE yshop_dine_production SET served=NULL");
        send("serving-second-order");
        assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_production WHERE served IS NULL", Integer.class));
        assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_production WHERE served=0", Integer.class));
    }
    @Test void batchConfirmationRetryUsesOriginalResultAndRejectsDifferentPayload() {
        var submitted = send("batch-idempotent-order");
        sql.update("UPDATE yshop_dine_order_batch SET state=10");
        sql.update("UPDATE yshop_store_order SET order_state=10");
        var order = orders.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StoreOrderDO>());
        var req = new DineOrderStateReqVO(); req.setTargetState(20); req.setExpectedVersion(order.getStateVersion()); req.setRequestId("batch-request-1");
        requests.advance(order.getId(), (Long) submitted.get("batchId"), 9L, req);
        requests.advance(order.getId(), (Long) submitted.get("batchId"), 9L, req);
        assertEquals(20, sql.queryForObject("SELECT state FROM yshop_dine_order_batch", Integer.class));
        assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order_status WHERE change_type='DINE_BATCH_REQUEST'", Integer.class));
        assertThrows(RuntimeException.class, () -> requests.advance(order.getId(), (Long) submitted.get("batchId"), 10L, req));
        req.setTargetState(50);
        assertThrows(RuntimeException.class, () -> requests.advance(order.getId(), (Long) submitted.get("batchId"), 9L, req));
    }
    @Test void concurrentIdenticalBatchRequestsApplyOnce() throws Exception {
        var submitted = send("batch-concurrent-order");
        sql.update("UPDATE yshop_dine_order_batch SET state=10");
        sql.update("UPDATE yshop_store_order SET order_state=10");
        var order = orders.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StoreOrderDO>());
        var req = new DineOrderStateReqVO(); req.setTargetState(20); req.setExpectedVersion(order.getStateVersion()); req.setRequestId("batch-concurrent-request");
        var pool = Executors.newFixedThreadPool(2); var gate = new CountDownLatch(1);
        try {
            Callable<Void> call = () -> { gate.await(); requests.advance(order.getId(), (Long) submitted.get("batchId"), 9L, req); return null; };
            var first = pool.submit(call); var second = pool.submit(call); gate.countDown();
            first.get(10, TimeUnit.SECONDS); second.get(10, TimeUnit.SECONDS);
            assertEquals(20, sql.queryForObject("SELECT state FROM yshop_dine_order_batch", Integer.class));
            assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order_status WHERE change_type='DINE_BATCH_REQUEST'", Integer.class));
        } finally { pool.shutdownNow(); }
    }
    @Test void decliningGiftDoesNotConsumeAndChangingChoiceCannotReplayRequest() {
        var user = new co.yixiang.yshop.module.member.api.user.dto.MemberUserRespDTO(); user.setId(7L); user.setStatus(0);
        when(members.getUser(7L)).thenReturn(user); when(levels.getDiscount(7L)).thenReturn(BigDecimal.ONE);
        var request = request("gift-choice-request");
        service.submit(7L, 0L, "member", request, null, false);
        verify(giftApi, never()).consume(anyLong(), anyLong(), anyLong(), any());
        service.submit(7L, 0L, "member", request, null, false);
        assertThrows(RuntimeException.class, () -> service.submit(7L, 0L, "member", request, null, true));
        assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_order_batch", Integer.class));
        assertEquals(0, new BigDecimal("24.00").compareTo(sql.queryForObject("SELECT pay_price FROM yshop_store_order", BigDecimal.class)));
    }
    @Test void acceptingGiftUsesOnlyVerifiedMemberAfterDiscountAndCoupon() {
        var user = new co.yixiang.yshop.module.member.api.user.dto.MemberUserRespDTO(); user.setId(7L); user.setStatus(0);
        when(members.getUser(7L)).thenReturn(user); when(levels.getDiscount(7L)).thenReturn(new BigDecimal("0.9"));
        when(giftApi.consume(eq(7L), anyLong(), anyLong(), any())).thenReturn(new BigDecimal("5.00"));
        when(giftApi.retain(eq(7L), anyLong(), anyLong(), any(), anyLong())).thenReturn(new BigDecimal("5.00"));
        var coupon = new co.yixiang.yshop.module.coupon.dal.dataobject.couponuser.CouponUserDO();
        coupon.setUserId(7); coupon.setType(0); coupon.setStatus(0); coupon.setLeast(BigDecimal.ZERO); coupon.setValue(new BigDecimal("2.00"));
        when(couponApi.getOne(any())).thenReturn(coupon);
        var req = request("gift-accept-request"); req.setCouponId("1");
        service.submit(7L, 0L, "member", req, null, true);
        verify(giftApi).consume(eq(7L), anyLong(), anyLong(), eq(new BigDecimal("19.60")));
        assertEquals(0, new BigDecimal("14.60").compareTo(sql.queryForObject("SELECT pay_price FROM yshop_store_order", BigDecimal.class)));
    }
    @Test void previewUsesServerPricesAndVerifiedMemberAndCapsGiftAtZeroPayable() {
        var user = new co.yixiang.yshop.module.member.api.user.dto.MemberUserRespDTO(); user.setId(7L); user.setStatus(0);
        when(members.getUser(7L)).thenReturn(user); when(levels.getDiscount(7L)).thenReturn(new BigDecimal("0.9"));
        when(giftQuery.availableAmount(7L)).thenReturn(new BigDecimal("100.00"));
        var req = new co.yixiang.yshop.module.order.controller.app.dineorder.DineBenefitOrderReqVO();
        org.springframework.beans.BeanUtils.copyProperties(request("preview-request"), req); req.setUseGift(true);
        var quote = service.previewBenefits(7L, req);
        assertEquals(0, new BigDecimal("21.60").compareTo((BigDecimal) quote.get("giftAmount")));
        assertEquals(0, BigDecimal.ZERO.compareTo((BigDecimal) quote.get("payableAmount")));
        req.setUseGift(false); quote = service.previewBenefits(7L, req);
        assertEquals(0, new BigDecimal("21.60").compareTo((BigDecimal) quote.get("payableAmount")));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_order_batch", Integer.class));
        verifyNoInteractions(giftApi);
        var foreign = new co.yixiang.yshop.module.coupon.dal.dataobject.couponuser.CouponUserDO(); foreign.setUserId(8);
        when(couponApi.getOne(any())).thenReturn(foreign); req.setCouponId("9");
        assertThrows(RuntimeException.class, () -> service.previewBenefits(7L, req));
    }
    @Test void additionsKeepOneOrderAndIndependentBatches() {
        var first=send("request-first");var second=send("request-second");
        assertEquals(first.get("orderId"),second.get("orderId"));assertNotEquals(first.get("batchId"),second.get("batchId"));
        assertEquals(1,sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order",Integer.class));
        assertEquals(2,sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_order_batch",Integer.class));
        assertEquals(0,new BigDecimal("48.00").compareTo(sql.queryForObject("SELECT total_price FROM yshop_store_order",BigDecimal.class)));
        assertEquals(4,sql.queryForObject("SELECT total_num FROM yshop_store_order",Integer.class));
        assertEquals(2,sql.queryForObject("SELECT COUNT(DISTINCT batch_id) FROM yshop_store_order_cart_info",Integer.class));
    }
    @Test void lostResponseReplayDoesNotDuplicateItemsOrStock() {
        assertEquals(send("request-retry"),send("request-retry"));
        assertEquals(1,sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order_cart_info",Integer.class));
        verify(products,times(1)).decProductStock(2,8L,"标准",0L,"");
        var changed=request("request-retry");changed.setNumber(List.of("3"));
        assertThrows(RuntimeException.class,()->service.submit(0L,0L,"guest",changed,null));
    }
    @Test void batchBecomesServedOnlyAfterAllEffectiveCupsAreServed() {
        send("serve-partial-batch");
        sql.update("UPDATE yshop_dine_order_batch SET state=20");
        sql.update("UPDATE yshop_store_order SET order_state=20");
        sql.update("UPDATE yshop_dine_production SET making=0, ready=1, served=1");
        var order = orders.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StoreOrderDO>());
        service.refresh(order.getId(), 9L);
        assertEquals(30, sql.queryForObject("SELECT state FROM yshop_dine_order_batch", Integer.class));
        assertEquals(30, sql.queryForObject("SELECT order_state FROM yshop_store_order", Integer.class));
        sql.update("UPDATE yshop_dine_production SET ready=2, served=2");
        sql.update("UPDATE yshop_store_order_cart_info SET served_time=CURRENT_TIMESTAMP");
        service.refresh(order.getId(), 9L);
        assertEquals(50, sql.queryForObject("SELECT state FROM yshop_dine_order_batch", Integer.class));
        assertEquals(50, sql.queryForObject("SELECT order_state FROM yshop_store_order", Integer.class));
    }
    @Test void legacyWholeBatchServingRecordsRemainingQuantity() {
        var submitted = send("serve-whole-batch");
        sql.update("UPDATE yshop_dine_order_batch SET state=40");
        sql.update("UPDATE yshop_store_order SET order_state=40");
        sql.update("UPDATE yshop_dine_production SET ready=2, served=1");
        var order = orders.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StoreOrderDO>());
        service.advance(order, (Long) submitted.get("batchId"), 50, order.getStateVersion(), 9L, null);
        assertEquals(2, sql.queryForObject("SELECT served FROM yshop_dine_production", Integer.class));
        assertEquals(50, sql.queryForObject("SELECT state FROM yshop_dine_order_batch", Integer.class));
        assertNotNull(sql.queryForObject("SELECT served_time FROM yshop_store_order_cart_info", LocalDateTime.class));
    }
    @Test void appendDoesNotResetPreviouslyServedProducts() {
        send("request-served");sql.update("UPDATE yshop_store_order SET order_state=50");
        sql.update("UPDATE yshop_dine_order_batch SET state=50,served_time=CURRENT_TIMESTAMP");
        sql.update("UPDATE yshop_dine_production SET ready=2");
        sql.update("UPDATE yshop_store_order_cart_info SET served_time=CURRENT_TIMESTAMP");
        send("request-new-items");
        assertEquals(50,sql.queryForObject("SELECT state FROM yshop_dine_order_batch WHERE batch_no=0",Integer.class));
        assertEquals(20,sql.queryForObject("SELECT state FROM yshop_dine_order_batch WHERE batch_no=1",Integer.class));
        assertEquals(2,sql.queryForObject("SELECT SUM(ready) FROM yshop_dine_production",Integer.class));
    }
    @Test void checkoutRejectsAppendAndInvalidTokenRejectsReplay() {
        send("request-payment");sql.update("UPDATE yshop_store_order SET order_state=60");
        assertThrows(RuntimeException.class,()->send("request-locked"));
        var invalid=request("request-payment");invalid.setTableSessionToken("other");
        assertThrows(RuntimeException.class,()->service.submit(0L,0L,"guest",invalid,null));
        assertEquals(1,sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_order_batch",Integer.class));
    }
    @Test void originalSubmissionCanReplayAfterBatchMemberBinding() {
        var first=send("request-before-binding");
        sql.update("UPDATE yshop_dine_order_batch SET member_id=123");
        assertEquals(first,send("request-before-binding"));
        assertEquals(1,sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_order_batch",Integer.class));
        verify(products,times(1)).decProductStock(2,8L,"标准",0L,"");
    }
    @Test void confirmedBatchCanContinueWhileAnotherBatchAwaitsConfirmation() {
        var first=send("request-original");send("request-additional");
        sql.update("UPDATE yshop_dine_order_batch SET state=10");
        sql.update("UPDATE yshop_store_order SET order_state=10");
        var order=orders.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StoreOrderDO>());
        service.advance(order,(Long) first.get("batchId"),20,order.getStateVersion(),9L,null);
        assertEquals(20,sql.queryForObject("SELECT state FROM yshop_dine_order_batch WHERE batch_no=0",Integer.class));
        assertEquals(10,sql.queryForObject("SELECT state FROM yshop_dine_order_batch WHERE batch_no=1",Integer.class));
        assertEquals(10,sql.queryForObject("SELECT order_state FROM yshop_store_order",Integer.class));
    }
    @Test void automaticAcceptanceCreatesOneKitchenTicketPerBatchAndReplayDoesNotPrintAgain() {
        Assumptions.assumeFalse(Boolean.getBoolean("codex.batch.mysql"));
        set(service, "kitchenPrintEnabled", true);
        var first = send("print-first-batch"); send("print-second-batch");
        assertEquals(first, send("print-first-batch"));
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_kitchen_print_task", Integer.class));
        assertEquals(2, sql.queryForObject("SELECT COUNT(DISTINCT batch_id) FROM yshop_kitchen_print_task", Integer.class));
        assertTrue(sql.queryForObject("SELECT snapshot FROM yshop_kitchen_print_task WHERE batch_id=?", String.class, first.get("batchId")).contains("少冰"));
    }
    @Test void changedItemStopsOldTicketAndReprintUsesCurrentContents() {
        Assumptions.assumeFalse(Boolean.getBoolean("codex.batch.mysql"));
        set(service, "kitchenPrintEnabled", true);
        var first = send("print-changed-batch");
        var order = orders.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StoreOrderDO>());
        Long taskId = sql.queryForObject("SELECT id FROM yshop_kitchen_print_task", Long.class);
        sql.update("UPDATE yshop_store_order_cart_info SET cart_info='不加冰'");
        service.refresh(order.getId(), 9L);
        assertEquals("UNKNOWN", sql.queryForObject("SELECT state FROM yshop_kitchen_print_task WHERE id=?", String.class, taskId));
        Long reprint = service.reprintKitchenTask(taskId, 9L, "reprint-request-1", "人工核对后补打");
        assertEquals(reprint, service.reprintKitchenTask(taskId, 9L, "reprint-request-1", "人工核对后补打"));
        assertTrue(sql.queryForObject("SELECT snapshot FROM yshop_kitchen_print_task WHERE id=?", String.class, reprint).contains("不加冰"));
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_kitchen_print_task", Integer.class));
    }
    @Test void taskCreationFailureRollsBackAutomaticAcceptanceAndCanRetrySubmission() {
        Assumptions.assumeFalse(Boolean.getBoolean("codex.batch.mysql"));
        set(service, "kitchenPrintEnabled", true);
        var printer = mock(KitchenPrintTaskService.class);
        doThrow(new IllegalStateException("打印任务写入失败")).when(printer).createFirst(anyLong(), anyLong(), anyString());
        set(service, "kitchenPrintTasks", printer);
        assertThrows(RuntimeException.class, () -> send("print-rollback-batch"));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_order_batch", Integer.class));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order", Integer.class));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_production", Integer.class));
        doNothing().when(printer).createFirst(anyLong(), anyLong(), anyString());
        send("print-rollback-batch");
        assertEquals(20, sql.queryForObject("SELECT state FROM yshop_dine_order_batch", Integer.class));
    }
    @Test void membersKeepTheirOwnDiscountSnapshotsUnderOneMainOrder() {
        for(long id:List.of(1L,2L)) {
            var member=new co.yixiang.yshop.module.member.api.user.dto.MemberUserRespDTO();member.setId(id);member.setStatus(0);
            when(members.getUser(id)).thenReturn(member);
        }
        when(levels.getDiscount(1L)).thenReturn(new BigDecimal("0.9"));when(levels.getDiscount(2L)).thenReturn(BigDecimal.ONE);
        var first=service.submit(1L,0L,"member",request("member-one-order"),null);
        when(levels.getDiscount(1L)).thenReturn(new BigDecimal("0.5"));
        var second=service.submit(2L,0L,"member",request("member-two-order"),null);
        assertEquals(first.get("orderId"),second.get("orderId"));
        assertEquals(0,new BigDecimal("45.60").compareTo(sql.queryForObject("SELECT pay_price FROM yshop_store_order",BigDecimal.class)));
        assertEquals(0L,sql.queryForObject("SELECT uid FROM yshop_store_order",Long.class));
        assertEquals(0,new BigDecimal("21.60").compareTo(sql.queryForObject("SELECT payable_amount FROM yshop_dine_order_batch WHERE member_id=1",BigDecimal.class)));
        assertEquals(0,new BigDecimal("24.00").compareTo(sql.queryForObject("SELECT payable_amount FROM yshop_dine_order_batch WHERE member_id=2",BigDecimal.class)));
    }
    @Test void v2BillSeparatesTwoBatchesFromTheSingleMainOrder() {
        var first=send("bill-first-order");send("bill-second-order");
        var old=mock(co.yixiang.yshop.module.order.api.dineorder.TableBillApi.class);
        var main=new co.yixiang.yshop.module.order.api.dineorder.TableBillApi.Order((String)first.get("orderId"),10,false,false,LocalDateTime.now(),"",new BigDecimal("48"),BigDecimal.ZERO,new BigDecimal("48"),List.of());
        var summary=new co.yixiang.yshop.module.order.api.dineorder.TableBillApi.Bill(5L,"A05",List.of(main),4,new BigDecimal("48"),BigDecimal.ZERO,BigDecimal.ZERO,new BigDecimal("48"),BigDecimal.ZERO);
        when(old.getCurrentBill(5L)).thenReturn(summary);
        var bill=new DineBatchBillService(old,orders,batchMapper,items,new ObjectMapper()).getCurrentBill(5L);
        assertEquals(1,bill.bill().orders().size());assertEquals(2,bill.batches().size());
        assertEquals(first.get("orderId"),bill.batches().get(1).orderNo());
        assertEquals("少冰",bill.batches().get(1).items().get(0).remark());
        sql.update("UPDATE yshop_store_order_cart_info SET number=0,cart_info='已改备注' WHERE batch_id=?",first.get("batchId"));
        var after=new DineBatchBillService(old,orders,batchMapper,items,new ObjectMapper()).getCurrentBill(5L);
        assertTrue(after.batches().get(0).items().isEmpty());
        assertEquals(2,after.batches().get(0).submittedItems().get(0).number());
        assertEquals("少冰",after.batches().get(0).submittedItems().get(0).remark());
        assertEquals(1,bill.batches().get(1).batchNo());
    }
    @Test void unpaidManualCheckoutCanReopenButUnknownOnlinePaymentCannot() {
        send("manual-checkout-reopen");
        sql.update("UPDATE yshop_store_order SET order_state=60,pay_type='offline'");
        var order=orders.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StoreOrderDO>());
        service.advance(order,null,50,order.getStateVersion(),9L,"尚未收款，继续点单");
        assertEquals(50,sql.queryForObject("SELECT order_state FROM yshop_store_order",Integer.class));
        sql.update("UPDATE yshop_store_order SET order_state=60,pay_type='online_pending_weixin'");
        var locked=orders.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StoreOrderDO>());
        assertThrows(RuntimeException.class,()->service.advance(locked,null,50,locked.getStateVersion(),9L,"不能解锁未知付款"));
        assertEquals(60,sql.queryForObject("SELECT order_state FROM yshop_store_order",Integer.class));
    }
    @Test void concurrentFirstSubmissionsSerializeOnTable() throws Exception {
        var pool=Executors.newFixedThreadPool(2);
        try {
            var a=pool.submit(()->send("concurrent-first"));var b=pool.submit(()->send("concurrent-second"));
            assertEquals(a.get(10,TimeUnit.SECONDS).get("orderId"),b.get(10,TimeUnit.SECONDS).get("orderId"));
            assertEquals(1,sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order",Integer.class));
        } finally { pool.shutdownNow(); }
    }
}

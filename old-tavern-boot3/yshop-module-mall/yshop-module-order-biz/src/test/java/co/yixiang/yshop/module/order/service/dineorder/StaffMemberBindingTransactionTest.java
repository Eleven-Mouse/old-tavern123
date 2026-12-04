package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.member.api.benefit.MemberLevelBenefitApi;
import co.yixiang.yshop.module.member.api.benefit.MemberPromotionGiftApi;
import co.yixiang.yshop.module.member.api.user.MemberUserApi;
import co.yixiang.yshop.module.member.api.user.dto.MemberUserRespDTO;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.StaffBindMemberReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.storeorderstatus.StoreOrderStatusService;
import co.yixiang.yshop.module.order.service.storeorder.AppStoreOrderService;
import co.yixiang.yshop.module.order.controller.app.order.param.AppOrderParam;
import co.yixiang.yshop.module.store.service.table.AppTableService;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffMemberBindingTransactionTest {
    private JdbcTemplate sql;
    private StoreOrderMapper orders;
    private StaffDineOrderService service;
    private StoreOrderStatusService audit;
    private final AtomicInteger consumptions = new AtomicInteger();
    private CountDownLatch consumptionStarted;
    private CountDownLatch allowCommit;
    private CountDownLatch secondLockAttempt;

    @BeforeEach
    void setup() throws Exception {
        var database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:staff-bind-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000");
        sql = new JdbcTemplate(database);
        var configuration = new MybatisConfiguration();
        configuration.addInterceptor(new LockObserver());
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(database); factory.setConfiguration(configuration);
        var sessionFactory = factory.getObject();
        configuration.addMapper(StoreOrderMapper.class);
        orders = new SqlSessionTemplate(sessionFactory).getMapper(StoreOrderMapper.class);
        // 用实际映射列建测试表，金额列与业务库一样按分保存。
        var columns = new StringBuilder("id bigint PRIMARY KEY");
        for (var field : TableInfoHelper.getTableInfo(StoreOrderDO.class).getFieldList()) {
            Class<?> type = field.getPropertyType();
            String ddl = type == BigDecimal.class ? "decimal(18,2)" : type == LocalDateTime.class ? "timestamp"
                    : type == Long.class ? "bigint" : type == Integer.class || type == Boolean.class ? "int" : "varchar(4096)";
            columns.append(", ").append(field.getColumn()).append(" ").append(ddl);
            if (field.getProperty().equals("deleted")) columns.append(" DEFAULT 0");
        }
        sql.execute("CREATE TABLE yshop_store_order (" + columns + ")");
        sql.execute("CREATE TABLE test_member (id bigint PRIMARY KEY, remain decimal(18,2))");
        sql.execute("CREATE TABLE test_benefit_log (order_id bigint, amount decimal(18,2))");
        sql.update("INSERT INTO test_member VALUES (7,100)");
        sql.update("INSERT INTO yshop_store_order (id,uid,table_id,dine_type,paid,order_state,state_version,total_price) VALUES (10,0,5,1,0,50,1,100)");

        var members = mock(MemberUserApi.class);
        var member = new MemberUserRespDTO(); member.setId(7L); member.setStatus(0);
        when(members.getUser(7L)).thenReturn(member);
        var levels = mock(MemberLevelBenefitApi.class);
        when(levels.getDiscount(7L)).thenReturn(new BigDecimal("0.90"));
        // 跨模块能力用同库事务桩替代；真实权益扣减另由会员模块集成测试覆盖。
        var gifts = mock(MemberPromotionGiftApi.class);
        when(gifts.consumeForOrder(eq(7L), eq(10L), any())).thenAnswer(call -> {
            consumptions.incrementAndGet();
            BigDecimal used = ((BigDecimal) call.getArgument(2)).min(amount("SELECT remain FROM test_member WHERE id=7"));
            sql.update("UPDATE test_member SET remain=remain-? WHERE id=7", used);
            sql.update("INSERT INTO test_benefit_log VALUES (10,?)", used);
            if (consumptionStarted != null) {
                consumptionStarted.countDown();
                assertTrue(allowCommit.await(5, TimeUnit.SECONDS));
            }
            return used;
        });
        var dine = mock(DineOrderService.class);
        when(dine.settlementPreview(10L)).thenAnswer(call -> Map.of("payableAmount", DinePayableAmount.of(orders.selectById(10L))));
        audit = mock(StoreOrderStatusService.class);
        var target = new StaffDineOrderService();
        ReflectionTestUtils.setField(target, "storeOrderMapper", orders);
        ReflectionTestUtils.setField(target, "memberUserApi", members);
        ReflectionTestUtils.setField(target, "memberLevelBenefitApi", levels);
        ReflectionTestUtils.setField(target, "memberPromotionGiftApi", gifts);
        ReflectionTestUtils.setField(target, "tableRuntimeApi", mock(TableRuntimeApi.class));
        ReflectionTestUtils.setField(target, "orderStatusService", audit);
        ReflectionTestUtils.setField(target, "dineOrderService", dine);
        var proxy = new ProxyFactory(target); proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(database), new AnnotationTransactionAttributeSource()));
        service = (StaffDineOrderService) proxy.getProxy();
    }

    @Test
    void staffSubmission_shouldResolveBusinessNumberUsingRealMapperAndCommitOnce() {
        prepareStaffSubmission(false);
        assertEquals("1980000000000000001", service.submit(3L, staffRequest()).get("orderId"));
        assertEquals(3L, orders.selectById(12L).getServerId());
        service.submit(3L, staffRequest());
        assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE id=12", Integer.class));
        assertEquals(9, sql.queryForObject("SELECT quantity FROM test_stock", Integer.class));
    }

    @Test
    void staffSubmissionFailure_shouldRollbackOrderStockAndBenefitLedger() {
        prepareStaffSubmission(true);
        assertThrows(IllegalStateException.class, () -> service.submit(3L, staffRequest()));
        assertNull(orders.selectById(12L));
        assertEquals(10, sql.queryForObject("SELECT quantity FROM test_stock", Integer.class));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM test_benefit_log WHERE order_id=12", Integer.class));
    }

    private AppOrderParam staffRequest() {
        var request = new AppOrderParam(); request.setTableId(5L); request.setRequestId("staff-create-1");
        return request;
    }

    private void prepareStaffSubmission(boolean failAfterAssignment) {
        sql.execute("CREATE TABLE test_stock (quantity int)");
        sql.update("INSERT INTO test_stock VALUES (10)");
        var ordering = mock(AppStoreOrderService.class);
        when(ordering.createDineOrder(eq(0L), any())).thenAnswer(call -> {
            if (orders.selectById(12L) == null) {
                orders.insert(StoreOrderDO.builder().id(12L).orderId("1980000000000000001")
                        .uid(0L).tableId(5L).dineType(1).shopId(1L).build());
                sql.update("UPDATE test_stock SET quantity=quantity-1");
                sql.update("INSERT INTO test_benefit_log VALUES (12,0)");
            }
            return Map.of("orderId", "1980000000000000001");
        });
        var tables = mock(AppTableService.class);
        when(tables.createStaffSession(5L)).thenReturn("staff-session");
        if (failAfterAssignment) doThrow(new IllegalStateException("模拟后续会话关联失败"))
                .when(tables).attachSessionOrder("staff-session", 5L);
        ReflectionTestUtils.setField(service, "appStoreOrderService", ordering);
        ReflectionTestUtils.setField(service, "appTableService", tables);
    }

    @Test
    void fractionalCentDiscount_shouldKeepOrderDeductionBalanceAndAuditEqual() {
        sql.update("UPDATE yshop_store_order SET total_price=100.05 WHERE id=10");
        service.bindMember(10L, 3L, request());
        StoreOrderDO order = orders.selectById(10L);
        assertEquals(new BigDecimal("10.01"), order.getDeductionPrice());
        assertEquals(new BigDecimal("90.04"), order.getGiftAmount());
        assertEquals(new BigDecimal("9.96"), amount("SELECT remain FROM test_member WHERE id=7"));
        assertEquals(order.getGiftAmount(), amount("SELECT amount FROM test_benefit_log WHERE order_id=10"));
        assertEquals(7L, order.getUid()); assertEquals(2, order.getStateVersion());
    }

    @Test
    void auditFailure_shouldRollbackOrderOwnershipAmountAndBenefitWritesTogether() {
        doThrow(new IllegalStateException("模拟绑定事务后续失败")).when(audit).create(anyLong(), anyLong(), anyString(), anyString(), anyString());
        assertThrows(IllegalStateException.class, () -> service.bindMember(10L, 3L, request()));
        StoreOrderDO order = orders.selectById(10L);
        assertEquals(0L, order.getUid()); assertEquals(1, order.getStateVersion());
        assertNull(order.getGiftAmount()); assertNull(order.getDeductionPrice());
        assertEquals(new BigDecimal("100.00"), amount("SELECT remain FROM test_member WHERE id=7"));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM test_benefit_log", Integer.class));
    }

    @Test
    void concurrentSameMemberBinding_shouldDeductOnlyOnce() throws Exception {
        consumptionStarted = new CountDownLatch(1); allowCommit = new CountDownLatch(1);
        secondLockAttempt = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            Future<Map<String, Object>> first = executor.submit(() -> service.bindMember(10L, 3L, request()));
            assertTrue(consumptionStarted.await(5, TimeUnit.SECONDS));
            Future<Map<String, Object>> second = executor.submit(() -> service.bindMember(10L, 3L, request()));
            assertTrue(secondLockAttempt.await(5, TimeUnit.SECONDS));
            allowCommit.countDown();
            assertEquals(new BigDecimal("0.00"), first.get(10, TimeUnit.SECONDS).get("payableAmount"));
            assertEquals(new BigDecimal("0.00"), second.get(10, TimeUnit.SECONDS).get("payableAmount"));
            assertEquals(1, consumptions.get());
            assertEquals(new BigDecimal("10.00"), amount("SELECT remain FROM test_member WHERE id=7"));
            assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM test_benefit_log", Integer.class));
            assertEquals(2, orders.selectById(10L).getStateVersion());
        } finally { allowCommit.countDown(); executor.shutdownNow(); }
    }

    private StaffBindMemberReqVO request() {
        var req = new StaffBindMemberReqVO(); req.setMemberId(7L); req.setExpectedVersion(1); req.setRequestId("bind-transaction");
        return req;
    }

    private BigDecimal amount(String query) { return sql.queryForObject(query, BigDecimal.class); }

    @Intercepts(@Signature(type = Executor.class, method = "query", args = {MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class}))
    private class LockObserver implements Interceptor {
        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            var statement = (MappedStatement) invocation.getArgs()[0];
            if (consumptionStarted != null && consumptionStarted.getCount() == 0
                    && statement.getBoundSql(invocation.getArgs()[1]).getSql().contains("FOR UPDATE")) {
                secondLockAttempt.countDown();
            }
            return invocation.proceed();
        }
    }
}

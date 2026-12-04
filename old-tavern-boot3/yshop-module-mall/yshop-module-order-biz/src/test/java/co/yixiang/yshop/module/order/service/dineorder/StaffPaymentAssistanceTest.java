package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.controller.app.staff.StaffPaymentAssistanceController;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.store.api.reminder.PaymentAssistanceReminderApi;
import co.yixiang.yshop.module.store.api.table.TableLookupApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.store.dal.dataobject.reminder.OperationReminderDO;
import co.yixiang.yshop.module.store.dal.mysql.reminder.OperationReminderMapper;
import co.yixiang.yshop.module.store.service.reminder.PaymentAssistanceReminderService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffPaymentAssistanceTest {
    private JdbcTemplate sql;
    private StaffPaymentAssistanceService service;
    private PaymentAssistanceReminderApi reminders;
    private TableRuntimeApi runtime;

    @BeforeEach void setup() throws Exception {
        var database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:staff-calls-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000");
        sql = new JdbcTemplate(database);
        var configuration = new MybatisConfiguration();
        var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(database); factory.setConfiguration(configuration);
        var sessionFactory = factory.getObject();
        configuration.addMapper(StoreOrderMapper.class); configuration.addMapper(OperationReminderMapper.class);
        var session = new SqlSessionTemplate(sessionFactory);
        var orders = session.getMapper(StoreOrderMapper.class);
        var reminderMapper = session.getMapper(OperationReminderMapper.class);
        createTable(StoreOrderDO.class); createTable(OperationReminderDO.class);
        var transactions = new DataSourceTransactionManager(database);
        var storeProxy = new ProxyFactory(new PaymentAssistanceReminderService(reminderMapper)); storeProxy.setProxyTargetClass(true);
        storeProxy.addAdvice(new TransactionInterceptor(transactions, new AnnotationTransactionAttributeSource()));
        reminders = (PaymentAssistanceReminderApi) storeProxy.getProxy();
        runtime = mock(TableRuntimeApi.class);
        var access = new StaffDineOrderAccessService(orders,mock(TableLookupApi.class));
        var permissions = mock(co.yixiang.yshop.module.system.api.permission.PermissionApi.class);
        when(permissions.hasAnyPermissions(anyLong(), any())).thenReturn(true);
        org.springframework.test.util.ReflectionTestUtils.setField(access, "permissions", permissions);
        var target = new StaffPaymentAssistanceService(reminders,orders,access,runtime);
        var proxy = new ProxyFactory(target); proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(transactions,new AnnotationTransactionAttributeSource()));
        service = (StaffPaymentAssistanceService) proxy.getProxy();
        login(3L,1L,UserTypeEnum.ADMIN.getValue());
        seed(1,1,0);
    }

    private void createTable(Class<?> type) {
        var info = TableInfoHelper.getTableInfo(type); var columns = new StringBuilder("id bigint PRIMARY KEY");
        for (var field : info.getFieldList()) {
            var t = field.getPropertyType();
            String ddl = t == BigDecimal.class ? "decimal(18,2)" : t == LocalDateTime.class ? "timestamp"
                    : t == Long.class ? "bigint" : t == Integer.class || t == Boolean.class ? "int" : "varchar(4096)";
            columns.append(", ").append(field.getColumn()).append(" ").append(ddl);
            if (field.getProperty().equals("deleted")) columns.append(" DEFAULT 0");
        }
        sql.execute("CREATE TABLE " + info.getTableName() + " (" + columns + ")");
    }

    private void seed(long id, long shopId, int status) {
        sql.update("INSERT INTO yshop_store_order(id,order_id,shop_id,table_id,table_code,dine_type,order_state,paid,pay_type,total_price,pay_price,deduction_price) VALUES(?,?,?,5,'A05',1,60,0,'offline',100,90,10)",id,"1980000000000000"+id,shopId);
        sql.update("INSERT INTO yshop_operation_reminder(id,shop_id,order_id,type,status,trigger_time) VALUES(?,?,?,'PAYMENT_ASSISTANCE',?,?)",id,shopId,id,status,LocalDateTime.now().plusSeconds(id));
    }

    private void login(Long id, Long shopId, Integer type) {
        var user = new LoginUser().setId(id).setShopId(shopId).setUserType(type);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user,"",AuthorityUtils.NO_AUTHORITIES));
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void list_shouldRecoverPersistedUnreadAndClaimedCallsAndComputeCurrentAmount() {
        seed(2,1,1); sql.update("UPDATE yshop_operation_reminder SET handler_id=3 WHERE id=2");
        var tasks = service.pending(); assertEquals(2,tasks.size());
        assertFalse(tasks.get(0).claimed()); assertTrue(tasks.get(1).claimedByMe());
        assertEquals("19800000000000001",tasks.get(0).orderNo());
        assertEquals(new BigDecimal("90.00"),tasks.get(0).payableAmount());
        assertEquals(5L,tasks.get(0).tableId());
    }

    @Test void list_shouldExcludeOtherShopHandledClosedPaidOnlineCancelledAndNonDineOrders() {
        seed(2,2,0); seed(3,1,2); seed(4,1,3); seed(5,1,0); seed(6,1,0); seed(7,1,0); seed(8,1,0);
        sql.update("UPDATE yshop_store_order SET paid=1,order_state=70 WHERE id=5");
        sql.update("UPDATE yshop_store_order SET pay_type='online_pending_weixin' WHERE id=6");
        sql.update("UPDATE yshop_store_order SET order_state=-10 WHERE id=7");
        sql.update("UPDATE yshop_store_order SET dine_type=0 WHERE id=8");
        assertEquals(List.of(1L),service.pending().stream().map(StaffPaymentAssistanceService.Task::id).toList());
    }

    @Test void claim_shouldPersistReceiverAndRemainVisibleWithoutMarkingPaymentOrChangingAmount() {
        service.claim(1L); service.claim(1L);
        assertTrue(service.pending().get(0).claimedByMe());
        assertEquals(1,sql.queryForObject("SELECT status FROM yshop_operation_reminder WHERE id=1",Integer.class));
        assertEquals(3L,sql.queryForObject("SELECT handler_id FROM yshop_operation_reminder WHERE id=1",Long.class));
        assertEquals(0,sql.queryForObject("SELECT paid FROM yshop_store_order WHERE id=1",Integer.class));
        assertEquals(60,sql.queryForObject("SELECT order_state FROM yshop_store_order WHERE id=1",Integer.class));
        assertEquals(new BigDecimal("90.00"),sql.queryForObject("SELECT pay_price FROM yshop_store_order WHERE id=1",BigDecimal.class));
        verify(runtime,times(2)).lockTables(List.of(5L));
    }

    @Test void concurrentStaff_shouldAllowOnlyOneReceiver() throws Exception {
        var start = new CountDownLatch(1); var pool = Executors.newFixedThreadPool(2);
        try {
            var futures = new ArrayList<Future<Boolean>>();
            for (long staff : List.of(3L,4L)) futures.add(pool.submit(() -> {
                login(staff,1L,UserTypeEnum.ADMIN.getValue()); start.await();
                try { service.claim(1L); return true; } catch (ServiceException conflict) { assertEquals(409,conflict.getCode()); return false; }
                finally { SecurityContextHolder.clearContext(); }
            }));
            start.countDown(); int successes=0; for (var future : futures) if(future.get(5,TimeUnit.SECONDS)) successes++;
            assertEquals(1,successes);
        } finally { pool.shutdownNow(); }
    }

    @Test void unreadLegacyReadAndReopenedStaleHandler_shouldBeClaimable() {
        sql.update("UPDATE yshop_operation_reminder SET status=0,handler_id=99 WHERE id=1");
        assertFalse(service.pending().get(0).claimed()); service.claim(1L);
        assertTrue(service.pending().get(0).claimedByMe());
        sql.update("UPDATE yshop_operation_reminder SET status=1,handler_id=NULL WHERE id=1");
        service.claim(1L); assertTrue(service.pending().get(0).claimedByMe());
    }

    @Test void closedPaidOrOnlineTransition_shouldRejectClaimAndDisappear() {
        sql.update("UPDATE yshop_operation_reminder SET status=3 WHERE id=1");
        assertThrows(ServiceException.class,()->service.claim(1L)); assertTrue(service.pending().isEmpty());
        sql.update("UPDATE yshop_operation_reminder SET status=0 WHERE id=1");
        sql.update("UPDATE yshop_store_order SET paid=1 WHERE id=1");
        assertThrows(ServiceException.class,()->service.claim(1L)); assertTrue(service.pending().isEmpty());
        sql.update("UPDATE yshop_store_order SET paid=0,pay_type='online_pending_weixin' WHERE id=1");
        assertThrows(ServiceException.class,()->service.claim(1L)); assertTrue(service.pending().isEmpty());
    }

    @Test void shopAndEmployeeIdentity_shouldBeCheckedBeforeClaim() {
        seed(2,2,0); assertThrows(ServiceException.class,()->service.claim(2L));
        login(3L,1L,UserTypeEnum.MEMBER.getValue());
        assertThrows(ServiceException.class,()->service.pending()); assertThrows(ServiceException.class,()->service.claim(1L));
        assertEquals(0,sql.queryForObject("SELECT status FROM yshop_operation_reminder WHERE id=2",Integer.class));
    }

    @Test void anotherStaffCannotOverwriteClaimAndUnknownReminderCannotBeClaimed() {
        service.claim(1L); login(4L,1L,UserTypeEnum.ADMIN.getValue());
        assertThrows(ServiceException.class,()->service.claim(1L)); assertFalse(service.pending().get(0).claimedByMe());
        assertThrows(ServiceException.class,()->service.claim(999L));
        assertEquals(3L,sql.queryForObject("SELECT handler_id FROM yshop_operation_reminder WHERE id=1",Long.class));
    }

    @Test void changesBetweenLocatingAndLocking_shouldBeRecheckedBeforeClaim() {
        for (String change : List.of("pay_type='online_pending_weixin'", "table_id=6")) {
            doAnswer(call -> {
                sql.update("UPDATE yshop_store_order SET " + change + " WHERE id=1");
                return List.of();
            }).when(runtime).lockTables(List.of(5L));
            assertThrows(ServiceException.class, () -> service.claim(1L));
            assertEquals(0,sql.queryForObject("SELECT status FROM yshop_operation_reminder WHERE id=1",Integer.class));
        }
    }

    @Configuration @EnableMethodSecurity
    static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean StaffPaymentAssistanceService service() { return mock(StaffPaymentAssistanceService.class); }
        @Bean StaffPaymentAssistanceController controller(StaffPaymentAssistanceService service) { return new StaffPaymentAssistanceController(service); }
    }
    @Test void controller_shouldRejectAnonymousAndEnforceSeparateQueryAndOperatePermissions() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            var controller = context.getBean(StaffPaymentAssistanceController.class);
            var permissions = context.getBean(SecurityFrameworkService.class);
            var target = context.getBean(StaffPaymentAssistanceService.class);
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test","guest",AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            assertThrows(AccessDeniedException.class,controller::pending); assertThrows(AccessDeniedException.class,()->controller.claim(1L));
            login(3L,1L,UserTypeEnum.ADMIN.getValue());
            when(permissions.hasPermission("order:dine-order:query")).thenReturn(true);
            controller.pending(); assertThrows(AccessDeniedException.class,()->controller.claim(1L));
            when(permissions.hasPermission("order:dine-order:operate")).thenReturn(true); controller.claim(1L);
            verify(target).pending(); verify(target).claim(1L); verifyNoMoreInteractions(target);
        }
    }
}

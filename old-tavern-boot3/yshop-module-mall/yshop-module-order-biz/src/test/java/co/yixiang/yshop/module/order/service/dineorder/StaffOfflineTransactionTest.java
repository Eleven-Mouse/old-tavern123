package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.session.Configuration;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** H2验证请求行锁、REQUIRES_NEW指纹及订单/结果同事务，不连接外部数据库。 */
class StaffOfflineTransactionTest {
    JdbcTemplate sql;
    StaffOfflineOrderServiceTest fixture;
    StaffOfflineOrderService service;
    @BeforeEach void setup() throws Exception {
        var db = new JdbcDataSource(); db.setURL("jdbc:h2:mem:staff-offline-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000");
        sql = new JdbcTemplate(db);
        sql.execute("CREATE TABLE yshop_staff_offline_request(request_id varchar(64) PRIMARY KEY,staff_id bigint NOT NULL,digest varchar(64),status varchar(16),order_no varchar(64))");
        sql.execute("CREATE TABLE business_orders(id varchar(64) PRIMARY KEY)");
        var factory = new SqlSessionFactoryBean(); factory.setDataSource(db);
        var config = new Configuration(); config.setMapUnderscoreToCamelCase(true); config.addMapper(StaffOfflineRequestMapper.class); factory.setConfiguration(config);
        var mapper = new SqlSessionTemplate(factory.getObject()).getMapper(StaffOfflineRequestMapper.class);
        var tx = new DataSourceTransactionManager(db);
        StaffOfflineRegistry registry = proxy(new StaffOfflineRegistry(mapper), tx);
        fixture = new StaffOfflineOrderServiceTest(); fixture.setup();
        service = proxy(new StaffOfflineOrderService(mapper, registry, fixture.sessions, fixture.tables,
                fixture.orders, fixture.items, fixture.ordering, fixture.members, fixture.stock, new ObjectMapper()), tx);
        when(fixture.ordering.createDineOrder(anyLong(), any())).thenAnswer(call -> {
            sql.update("INSERT INTO business_orders VALUES('original-order')"); return Map.of("orderId", "original-order");
        });
    }
    @SuppressWarnings("unchecked") private <T> T proxy(T target, DataSourceTransactionManager tx) {
        var factory = new ProxyFactory(target); factory.setProxyTargetClass(true);
        factory.addAdvice(new TransactionInterceptor(tx, new AnnotationTransactionAttributeSource())); return (T) factory.getProxy();
    }
    @Test void priceFailureRollsBackBusinessButPreservesFingerprintAndRejectsChangedPayload() {
        fixture.stored.setTotalPrice(new BigDecimal("21.00"));
        assertThrows(ServiceException.class, () -> service.submit(1L, fixture.req));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM business_orders", Integer.class));
        assertEquals("RESERVED", sql.queryForObject("SELECT status FROM yshop_staff_offline_request", String.class));
        assertNotNull(sql.queryForObject("SELECT digest FROM yshop_staff_offline_request", String.class));
        fixture.req.setExpectedTotal(new BigDecimal("21.00"));
        assertThrows(ServiceException.class, () -> service.submit(1L, fixture.req));
        verify(fixture.ordering, times(1)).createDineOrder(anyLong(), any());
    }
    @Test void concurrentIdenticalSubmissionsProduceExactlyOneCommittedOrder() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            var a = executor.submit(() -> service.submit(1L, fixture.req));
            var b = executor.submit(() -> service.submit(1L, fixture.req));
            assertEquals("original-order", a.get(8, TimeUnit.SECONDS).get("orderId"));
            assertEquals("original-order", b.get(8, TimeUnit.SECONDS).get("orderId"));
            assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM business_orders", Integer.class));
            assertEquals("DELIVERED", sql.queryForObject("SELECT status FROM yshop_staff_offline_request", String.class));
            verify(fixture.ordering, times(1)).createDineOrder(anyLong(), any());
        } finally { executor.shutdownNow(); }
    }
    @Test void serverConfirmedCancellationRejectsLateOriginalRequest() {
        assertEquals("CANCELLED", service.status(1L, fixture.req.getRequestId(), true).get("status"));
        assertThrows(ServiceException.class, () -> service.submit(1L, fixture.req));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM business_orders", Integer.class));
    }
    @Test void responseLossReturnsCommittedResultEvenAfterSessionInvalidated() {
        assertEquals("DELIVERED", service.submit(1L, fixture.req).get("status"));
        doThrow(new ServiceException(409, "已清台")).when(fixture.tables).validateAccess(anyLong(), anyString());
        assertEquals("original-order", service.submit(1L, fixture.req).get("orderId"));
        assertEquals("DELIVERED", service.status(1L, fixture.req.getRequestId(), false).get("status"));
        verify(fixture.ordering, times(1)).createDineOrder(anyLong(), any());
    }
}

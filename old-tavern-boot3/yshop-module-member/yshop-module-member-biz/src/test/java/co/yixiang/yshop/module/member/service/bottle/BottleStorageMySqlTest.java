package co.yixiang.yshop.module.member.service.bottle;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.member.dal.mysql.bottle.*;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "BOTTLE_MYSQL_URL", matches = "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/bottle_lab.*")
class BottleStorageMySqlTest {
    private JdbcTemplate sql;
    private BottleStorageService service;
    private TransactionTemplate transaction;
    private ProductThumbnailApi thumbnails;

    @BeforeEach void setup() throws Exception {
        String url = System.getenv("BOTTLE_MYSQL_URL");
        var ds = new DriverManagerDataSource(url, "root", "");
        sql = new JdbcTemplate(ds);
        String dir = sql.queryForObject("SELECT @@datadir", String.class);
        assertTrue(dir != null && dir.replace('\\', '/').contains("/bottle-mysql/data/"), "拒绝连接非本次临时实例");
        assertEquals("bottle_lab", sql.queryForObject("SELECT DATABASE()", String.class));
        var config = new MybatisConfiguration();
        var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(ds); factory.setConfiguration(config);
        var sf = factory.getObject();
        config.addMapper(BottleStorageMapper.class); config.addMapper(BottleWithdrawalMapper.class); config.addMapper(MemberUserMapper.class);
        var session = new SqlSessionTemplate(sf);
        var target = new BottleStorageService();
        ReflectionTestUtils.setField(target, "storage", session.getMapper(BottleStorageMapper.class));
        ReflectionTestUtils.setField(target, "withdrawals", session.getMapper(BottleWithdrawalMapper.class));
        ReflectionTestUtils.setField(target, "members", session.getMapper(MemberUserMapper.class));
        thumbnails = mock(ProductThumbnailApi.class);
        ReflectionTestUtils.setField(target, "thumbnails", thumbnails);
        var manager = new DataSourceTransactionManager(ds);
        transaction = new TransactionTemplate(manager);
        var proxy = new ProxyFactory(target);
        proxy.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
        service = (BottleStorageService) proxy.getProxy();
    }
    private long newBottle(int quantity) {
        String key = UUID.randomUUID().toString();
        sql.update("INSERT INTO yshop_bottle_storage(member_id,name,specification,photo,initial_quantity,remaining_quantity,expire_time,remark,operator_id,create_time,request_id) VALUES(14,'test','700ml','photo',?,?,DATE_ADD(NOW(), INTERVAL 1 DAY),'test',9,NOW(6),?)", quantity, quantity, key);
        return sql.queryForObject("SELECT id FROM yshop_bottle_storage WHERE request_id=?", Long.class, key);
    }
    private int remaining(long id) { return sql.queryForObject("SELECT remaining_quantity FROM yshop_bottle_storage WHERE id=?", Integer.class, id); }
    private int sum(long id) { return sql.queryForObject("SELECT COALESCE(SUM(quantity),0) FROM yshop_bottle_withdrawal WHERE storage_id=?", Integer.class, id); }
    @Test void memberNumberPartialSearchIsPerformedByMysql() {
        var result = service.search("014");
        assertTrue(result.stream().anyMatch(m -> m.id().equals(14L) && m.memberCode().equals("M0000000014")));
        assertTrue(result.size() <= 20);
        assertFalse(result.stream().anyMatch(m -> m.id().equals(25L)));
    }
    @Test void parallelWithdrawalsCannotOverspendAndRetryDoesNotDeductAgain() throws Exception {
        long id = newBottle(3);
        var ready = new CountDownLatch(2); var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<String>> jobs = new ArrayList<>();
            for (int i=0; i<2; i++) {
                String request = "race_" + UUID.randomUUID().toString().replace("-", "");
                jobs.add(executor.submit(() -> { ready.countDown(); start.await();
                    try { service.withdraw(new BottleStorageService.Withdraw(14L,id,2,request),9L); return request; }
                    catch (ServiceException ex) { return "rejected"; }
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS)); start.countDown();
            var results = List.of(jobs.get(0).get(20, TimeUnit.SECONDS), jobs.get(1).get(20, TimeUnit.SECONDS));
            assertEquals(1, results.stream().filter("rejected"::equals).count());
            String successful = results.stream().filter(r -> !r.equals("rejected")).findFirst().orElseThrow();
            assertEquals(1, remaining(id)); assertEquals(2, sum(id));
            service.withdraw(new BottleStorageService.Withdraw(14L,id,2,successful),9L);
            assertEquals(1, remaining(id)); assertEquals(2, sum(id));
            assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_bottle_withdrawal WHERE storage_id=?", Integer.class,id));
        } finally { executor.shutdownNow(); }
    }
    @Test void simultaneousSameRequestIsIdempotent() throws Exception {
        long id = newBottle(4);
        String request = "same_" + UUID.randomUUID().toString().replace("-", "");
        var ready = new CountDownLatch(2); var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Long> action = () -> { ready.countDown(); start.await(); return service.withdraw(new BottleStorageService.Withdraw(14L,id,2,request),9L); };
            var first = executor.submit(action); var second = executor.submit(action);
            assertTrue(ready.await(10, TimeUnit.SECONDS)); start.countDown();
            assertEquals(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
            assertEquals(2, remaining(id)); assertEquals(2, sum(id));
            assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_bottle_withdrawal WHERE storage_id=?", Integer.class,id));
            assertThrows(ServiceException.class, () -> service.withdraw(new BottleStorageService.Withdraw(14L,id,1,request),9L));
        } finally { executor.shutdownNow(); }
    }
    @Test void registrationRetryReturnsOriginalAndRejectsChangedPayload() throws Exception {
        when(thumbnails.prepare("photo")).thenReturn(true);
        String request = "create_" + UUID.randomUUID().toString().replace("-", "");
        String expiry = java.time.LocalDateTime.now().plusDays(1).withMinute(0).format(java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm"));
        var req = new BottleStorageService.Create(14L,"wine","700ml","photo",3,expiry,"remark",request);
        Long id = service.create(req,9L);
        assertEquals(id, service.create(req,9L));
        assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_bottle_storage WHERE request_id=?", Integer.class,request));
        var changed = new BottleStorageService.Create(14L,"wine","700ml","photo",2,expiry,"remark",request);
        assertThrows(ServiceException.class, () -> service.create(changed,9L));
        assertEquals(3, remaining(id));
    }
    @Test void transactionRollbackRestoresQuantityAndRemovesFlow() {
        long id = newBottle(2);
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            service.withdraw(new BottleStorageService.Withdraw(14L,id,1,"rollback_" + UUID.randomUUID().toString().replace("-", "")),9L);
            throw new IllegalStateException("模拟后续失败");
        }));
        assertEquals(2, remaining(id)); assertEquals(0, sum(id));
        assertThrows(ServiceException.class, () -> service.withdraw(new BottleStorageService.Withdraw(25L,id,1,"wrong_member_123"),9L));
        assertThrows(ServiceException.class, () -> service.withdraw(new BottleStorageService.Withdraw(14L,id,3,"excess_count_123"),9L));
        assertEquals(2, remaining(id)); assertEquals(0, sum(id));
    }
}

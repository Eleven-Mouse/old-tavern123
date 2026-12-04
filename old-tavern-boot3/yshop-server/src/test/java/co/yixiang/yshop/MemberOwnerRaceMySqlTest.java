package co.yixiang.yshop;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.member.api.user.MemberUserApi;
import co.yixiang.yshop.module.member.api.user.dto.MemberUserRespDTO;
import co.yixiang.yshop.module.member.controller.admin.operation.MemberOperationReqVO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.*;
import co.yixiang.yshop.module.member.dal.dataobject.operation.*;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.*;
import co.yixiang.yshop.module.member.dal.mysql.operation.*;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.member.service.benefit.MemberOperationService;
import co.yixiang.yshop.module.member.service.benefit.MemberPointService;
import co.yixiang.yshop.module.order.api.attribution.CustomerOwnerApiImpl;
import co.yixiang.yshop.module.order.dal.dataobject.attribution.*;
import co.yixiang.yshop.module.order.dal.mysql.attribution.*;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.accounting.StaffShopScope;
import co.yixiang.yshop.module.order.service.attribution.CustomerAttributionService;
import co.yixiang.yshop.module.store.api.storeshop.StoreShopApi;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import co.yixiang.yshop.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/** 仅在专用临时 MySQL 数据库中执行，验证真实跨模块服务共用会员行锁。 */
@EnabledIfSystemProperty(named = "codex.member.owner.mysql", matches = "true")
class MemberOwnerRaceMySqlTest {
    private CountDownLatch winnerLocked;
    private CountDownLatch loserAttempted;
    private CountDownLatch release;
    private volatile String winner;
    private JdbcTemplate sql;
    private TransactionTemplate tx;
    private SqlSessionTemplate session;
    private CustomerAttributionService attribution;
    private MemberOperationService operations;

    class CoordinatedPoints extends MemberPointService {
        @Override public void lockAccount(Long id) {
            if ("open".equals(winner)) loserAttempted.countDown();
            super.lockAccount(id);
            if ("bind".equals(winner)) pause();
        }
        @Override public MemberUserDO lockMember(Long id) {
            if ("bind".equals(winner)) loserAttempted.countDown();
            var member = super.lockMember(id);
            if ("open".equals(winner)) pause();
            return member;
        }
        private void pause() {
            winnerLocked.countDown();
            try { if (!release.await(15, TimeUnit.SECONDS)) throw new IllegalStateException("等待并发测试超时"); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
        }
    }

    @Test void bindingFirstIncludesOwnerAndOpeningFirstNeverBackfills() throws Exception {
        setup();
        runRace(1L, "bind", 3L);
        assertEquals(3L, sql.queryForObject("SELECT employee_id FROM yshop_member_performance WHERE member_id=1", Long.class));
        assertEquals("员工甲", sql.queryForObject("SELECT employee_name FROM yshop_member_performance WHERE member_id=1", String.class));
        runRace(2L, "open", 3L);
        assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_customer_attribution WHERE member_id=2", Integer.class));
        assertNull(sql.queryForObject("SELECT employee_id FROM yshop_member_performance WHERE member_id=2", Long.class));
    }

    private void setup() throws Exception {
        String database = System.getProperty("codex.owner.test.database", "codex_owner_race_test");
        assertTrue(database.matches("codex_owner_race_test(_[0-9]+)?"));
        var ds = new DriverManagerDataSource("jdbc:mysql://127.0.0.1:33378/" + database + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai", "root", "");
        sql = new JdbcTemplate(ds);
        assertEquals(database, sql.queryForObject("SELECT DATABASE()", String.class));
        assertEquals(33378, sql.queryForObject("SELECT @@port", Integer.class));
        assertTrue(sql.queryForObject("SELECT @@datadir", String.class).replace('\\', '/').endsWith("/tmp/member-owner-race/mysql-data/"));
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        var config = new MybatisConfiguration(); var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(ds); factory.setConfiguration(config);
        var sf = factory.getObject();
        for (var mapper : List.of(MemberUserMapper.class, MemberPointLogMapper.class, MemberOperationMapper.class,
                MemberQualificationMapper.class, MemberTagMapper.class, MemberLevelMapper.class, MemberBenefitConfigMapper.class,
                MemberDrinkGrantMapper.class, MemberGiftMapper.class, MemberPerformanceMapper.class, CustomerInvitationMapper.class,
                CustomerAttributionMapper.class, CustomerOrderAttributionMapper.class, CustomerAttributionQueryMapper.class, StoreOrderMapper.class)) config.addMapper(mapper);
        session = new SqlSessionTemplate(sf);
        for (var type : List.of(MemberUserDO.class, MemberPointLogDO.class, MemberOperationDO.class, MemberQualificationDO.class,
                MemberTagDO.class, MemberLevelDO.class, MemberBenefitConfigDO.class, MemberDrinkGrantDO.class, MemberGiftDO.class,
                MemberPerformanceDO.class, CustomerInvitationDO.class, CustomerAttributionDO.class, CustomerOrderAttributionDO.class)) table(type);
        sql.execute("ALTER TABLE yshop_user ADD COLUMN gift_remain DECIMAL(18,2) DEFAULT 0");
        sql.execute("CREATE UNIQUE INDEX uk_owner_member ON yshop_customer_attribution(member_id)");
        sql.execute("CREATE UNIQUE INDEX uk_invite_hash ON yshop_customer_invitation(token_hash)");
        sql.execute("CREATE UNIQUE INDEX uk_operation_request ON yshop_member_operation(request_id)");
        sql.execute("CREATE UNIQUE INDEX uk_performance_operation ON yshop_member_performance(operation_id)");
        sql.execute("CREATE TABLE yshop_store_order(id BIGINT PRIMARY KEY,uid BIGINT,paid INT,payable_amount DECIMAL(10,2),pay_price DECIMAL(10,2),dine_model INT)");
        sql.execute("CREATE TABLE yshop_dine_order_batch(id BIGINT PRIMARY KEY,order_id BIGINT,member_id BIGINT,payable_amount DECIMAL(10,2))");
        sql.update("INSERT INTO yshop_user(id,status,integral,nickname) VALUES(1,0,0,'会员甲'),(2,0,0,'会员乙')");
        sql.update("INSERT INTO yshop_member_level(id,name,discount) VALUES(1,'VIP',0.9)");
        var points = new CoordinatedPoints(); inject(points,"users",MemberUserMapper.class); inject(points,"logs",MemberPointLogMapper.class);
        var json = new ObjectMapper().registerModule(new JavaTimeModule()); ReflectionTestUtils.setField(points,"json",json);
        var users = mock(AdminUserApi.class); when(users.getUser(anyLong())).thenAnswer(call -> { var u = new AdminUserRespDTO(); u.setId(call.getArgument(0)); u.setNickname("员工甲"); u.setStatus(0); return u; });
        var members = mock(MemberUserApi.class); when(members.getUser(anyLong())).thenAnswer(call -> { var u = new MemberUserRespDTO(); u.setId(call.getArgument(0)); u.setStatus(0); return u; });
        var ownerApi = new CustomerOwnerApiImpl(session.getMapper(CustomerAttributionMapper.class), users);
        operations = new MemberOperationService();
        inject(operations,"users",MemberUserMapper.class); inject(operations,"operations",MemberOperationMapper.class); inject(operations,"qualifications",MemberQualificationMapper.class);
        inject(operations,"levels",MemberLevelMapper.class); inject(operations,"tags",MemberTagMapper.class); inject(operations,"configs",MemberBenefitConfigMapper.class);
        inject(operations,"drinks",MemberDrinkGrantMapper.class); inject(operations,"pointLogs",MemberPointLogMapper.class); inject(operations,"giftMapper",MemberGiftMapper.class);
        inject(operations,"performance",MemberPerformanceMapper.class); ReflectionTestUtils.setField(operations,"points",points); ReflectionTestUtils.setField(operations,"customerOwner",ownerApi); ReflectionTestUtils.setField(operations,"json",json);
        var target = new CustomerAttributionService(session.getMapper(CustomerInvitationMapper.class), session.getMapper(CustomerAttributionMapper.class),
                session.getMapper(CustomerOrderAttributionMapper.class), session.getMapper(CustomerAttributionQueryMapper.class), session.getMapper(StoreOrderMapper.class),
                members, points, users, new StaffShopScope(mock(StoreShopApi.class)));
        var proxy = new ProxyFactory(target); proxy.setProxyTargetClass(true); proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(ds), new AnnotationTransactionAttributeSource()));
        attribution = (CustomerAttributionService) proxy.getProxy();
    }

    private void runRace(Long memberId, String first, Long employeeId) throws Exception {
        login(employeeId, 2); var invitation = attribution.issue(null); SecurityContextHolder.clearContext();
        winnerLocked = new CountDownLatch(1); loserAttempted = new CountDownLatch(1); release = new CountDownLatch(1); winner = first;
        var pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Object> bind = () -> { login(memberId,1); try { return attribution.bind(invitation.token()); } finally { SecurityContextHolder.clearContext(); } };
            Callable<Object> open = () -> tx.execute(s -> operations.submitIndependent(request(memberId), employeeId));
            var firstTask = pool.submit("bind".equals(first) ? bind : open);
            assertTrue(winnerLocked.await(15, TimeUnit.SECONDS));
            var secondTask = pool.submit("bind".equals(first) ? open : bind);
            assertTrue(loserAttempted.await(15, TimeUnit.SECONDS));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (sql.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits", Integer.class) == 0 && System.nanoTime() < deadline) Thread.sleep(25);
            assertTrue(sql.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits", Integer.class) > 0, "第二个操作应等待会员行锁");
            assertFalse(secondTask.isDone());
            release.countDown(); firstTask.get(20, TimeUnit.SECONDS); secondTask.get(20, TimeUnit.SECONDS);
        } finally { release.countDown(); pool.shutdownNow(); SecurityContextHolder.clearContext(); }
    }

    private MemberOperationReqVO request(Long member) {
        var req = new MemberOperationReqVO(); req.setMemberId(member); req.setRequestId("owner_race_open_" + member); req.setAction("OPEN"); req.setVersion(0);
        req.setLevelId(1L); req.setDiscount(new BigDecimal("0.9")); req.setPermanent(true); req.setPaidAmount(new BigDecimal("100"));
        req.setReceipt("测试凭证"); req.setReceiptConfirmed(true); req.setGiftAmount(BigDecimal.ZERO); req.setPoints(0L); req.setDrinkQuantity(0);
        req.setReason("测试办理"); req.setTags(List.of()); req.setPublicTags(List.of()); return req;
    }
    private void login(Long id, int type) { SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(id).setUserType(type).setShopId(1L), "", List.of())); }
    private void inject(Object target, String name, Class<?> mapper) { ReflectionTestUtils.setField(target, name, session.getMapper(mapper)); }
    private void table(Class<?> type) {
        var info = TableInfoHelper.getTableInfo(type); var cols = new StringBuilder("id BIGINT AUTO_INCREMENT PRIMARY KEY");
        for (var field : info.getFieldList()) {
            var t = field.getPropertyType(); String kind = t == BigDecimal.class ? "DECIMAL(18,4)" : t == LocalDateTime.class ? "DATETIME(6)" : t == LocalDate.class ? "DATE" : t == Long.class ? "BIGINT" : t == Integer.class || t == Boolean.class ? "INT" : List.of("payload", "beforePayload", "allocations").contains(field.getProperty()) ? "TEXT" : "VARCHAR(255)";
            cols.append(", ").append(field.getColumn()).append(" ").append(kind);
            if (field.getProperty().equals("deleted")) cols.append(" DEFAULT 0");
        }
        sql.execute("CREATE TABLE " + info.getTableName() + "(" + cols + ")");
    }
}

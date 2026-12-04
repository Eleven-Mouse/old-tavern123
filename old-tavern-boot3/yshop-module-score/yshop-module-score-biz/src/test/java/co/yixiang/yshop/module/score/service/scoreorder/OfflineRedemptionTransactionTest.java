package co.yixiang.yshop.module.score.service.scoreorder;

import co.yixiang.yshop.module.score.dal.dataobject.offline.*;
import co.yixiang.yshop.module.score.dal.dataobject.scoreproduct.ScoreProductDO;
import co.yixiang.yshop.module.score.dal.mysql.offline.*;
import co.yixiang.yshop.module.score.dal.mysql.scoreproduct.ScoreProductMapper;
import co.yixiang.yshop.module.member.dal.dataobject.operation.MemberPointLogDO;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.operation.MemberPointLogMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.member.service.benefit.MemberPointService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.h2.jdbcx.JdbcDataSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OfflineRedemptionTransactionTest {
    JdbcTemplate sql; TransactionTemplate tx; OfflineRedemptionService service;
    @BeforeEach void setup() throws Exception {
        var local = new JdbcDataSource();
        local.setURL("jdbc:h2:mem:redemption-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000;NON_KEYWORDS=VALUE");
        javax.sql.DataSource source = Boolean.getBoolean("codex.operation.mysql")
                ? new org.springframework.jdbc.datasource.DriverManagerDataSource("jdbc:mysql://127.0.0.1:33377/codex_member_operation_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai", "root", "") : local;
        sql = new JdbcTemplate(source); tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        if (Boolean.getBoolean("codex.operation.mysql")) {
            assertEquals("codex_member_operation_test", sql.queryForObject("SELECT DATABASE()", String.class));
            assertEquals(33377, sql.queryForObject("SELECT @@port", Integer.class));
            assertTrue(sql.queryForObject("SELECT @@datadir", String.class).replace('\\','/').endsWith("/tmp/member-operation/mysql-data/"));
            for (String table : List.of("yshop_user", "yshop_member_point_log", "yshop_score_product", "yshop_score_offline_redemption", "yshop_score_stock_log")) sql.execute("DROP TABLE IF EXISTS " + table);
        }
        var config = new MybatisConfiguration(); var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(source); factory.setConfiguration(config);
        var sf = factory.getObject();
        for (var type : List.of(MemberUserMapper.class, MemberPointLogMapper.class, ScoreProductMapper.class, OfflineRedemptionMapper.class, GiftStockLogMapper.class)) config.addMapper(type);
        var session = new SqlSessionTemplate(sf);
        for (var type : List.of(MemberUserDO.class, MemberPointLogDO.class, ScoreProductDO.class, OfflineRedemptionDO.class, GiftStockLogDO.class)) {
            var info = TableInfoHelper.getTableInfo(type); var columns = new StringBuilder("id bigint AUTO_INCREMENT PRIMARY KEY");
            for (var field : info.getFieldList()) {
                var t = field.getPropertyType(); String sqlType = t == BigDecimal.class ? "decimal(18,2)" : t == LocalDateTime.class ? "timestamp"
                        : t == Long.class ? "bigint" : t == Integer.class || t == Boolean.class ? "int" : List.of("payload", "beforePayload", "allocations").contains(field.getProperty()) ? "text" : "varchar(255)";
                columns.append(", ").append(field.getColumn()).append(" ").append(sqlType);
                if (field.getProperty().equals("deleted")) columns.append(" DEFAULT 0");
            }
            sql.execute("CREATE TABLE " + info.getTableName() + "(" + columns + ")");
        }
        sql.execute("CREATE UNIQUE INDEX uk_point_request ON yshop_member_point_log(request_id)");
        sql.execute("CREATE UNIQUE INDEX uk_redeem_request ON yshop_score_offline_redemption(request_id)");
        sql.update("INSERT INTO yshop_user(id,status,integral) VALUES(1,0,100),(2,0,100)");
        sql.update("INSERT INTO yshop_score_product(id,title,score,stock,sales,is_switch) VALUES(1,'杯垫',20,5,0,1)");
        var points = new MemberPointService(); ReflectionTestUtils.setField(points,"users",session.getMapper(MemberUserMapper.class));
        ReflectionTestUtils.setField(points,"logs",session.getMapper(MemberPointLogMapper.class)); ReflectionTestUtils.setField(points,"json",new ObjectMapper());
        for (long memberId : List.of(1L, 2L)) {
            tx.execute(s -> { points.prepareHistory(memberId); return null; });
            Long lot = sql.queryForObject("SELECT id FROM yshop_member_point_log WHERE member_id=?", Long.class, memberId);
            tx.execute(s -> { points.setExpiry(memberId, lot, LocalDateTime.now().plusDays(10).withNano(0), "历史期限已核对", 9L); return null; });
        }
        service = new OfflineRedemptionService(); ReflectionTestUtils.setField(service,"points",points);
        ReflectionTestUtils.setField(service,"products",session.getMapper(ScoreProductMapper.class)); ReflectionTestUtils.setField(service,"redemptions",session.getMapper(OfflineRedemptionMapper.class)); ReflectionTestUtils.setField(service,"stockLogs",session.getMapper(GiftStockLogMapper.class));
    }
    long value(String query) { return sql.queryForObject(query, Long.class); }
    Long redeem(String request, Long member, int quantity) { return tx.execute(s -> service.redeem(request, member, 1L, quantity, "当面兑换", 9L)); }
    @Test void quantityMultipliesPointsAndRetryDoesNotDebitAgain() {
        Long id = redeem("redeem_request_1",1L,3); assertEquals(id,redeem("redeem_request_1",1L,3));
        assertEquals(40,value("SELECT integral FROM yshop_user WHERE id=1")); assertEquals(2,value("SELECT stock FROM yshop_score_product WHERE id=1"));
        assertEquals(60,value("SELECT total_points FROM yshop_score_offline_redemption")); assertEquals(1,value("SELECT COUNT(*) FROM yshop_score_stock_log"));
        assertThrows(RuntimeException.class, () -> redeem("redeem_request_1",1L,2));
    }
    @Test void pendingCancellationRestoresExactlyOnceAndBlocksDelivery() {
        Long id = redeem("redeem_request_1",1L,2);
        tx.execute(s -> { service.cancel(id,"顾客取消",false,true,9L); return null; });
        tx.execute(s -> { service.cancel(id,"顾客取消",false,true,9L); return null; });
        assertEquals(100,value("SELECT integral FROM yshop_user WHERE id=1")); assertEquals(5,value("SELECT stock FROM yshop_score_product WHERE id=1"));
        assertThrows(RuntimeException.class, () -> tx.execute(s -> { service.deliver(id,9L); return null; }));
    }
    @Test void deliveredGiftRequiresActualReturnAndCanAvoidRestockingDamagedItem() {
        Long id = redeem("redeem_request_1",1L,1);
        tx.execute(s -> { service.deliver(id,9L); service.deliver(id,9L); return null; });
        assertThrows(RuntimeException.class, () -> tx.execute(s -> { service.cancel(id,"取消",false,true,9L); return null; }));
        tx.execute(s -> { service.cancel(id,"已收回但破损",true,false,9L); return null; });
        assertEquals(100,value("SELECT integral FROM yshop_user WHERE id=1")); assertEquals(4,value("SELECT stock FROM yshop_score_product WHERE id=1"));
        assertEquals(3,value("SELECT status FROM yshop_score_offline_redemption"));
    }
    @Test void stockLogFailureRollsBackAccountStockAndRedemption() {
        GiftStockLogMapper broken = mock(GiftStockLogMapper.class); doThrow(new IllegalStateException("模拟流水故障")).when(broken).insert(any(GiftStockLogDO.class)); ReflectionTestUtils.setField(service,"stockLogs",broken);
        assertThrows(IllegalStateException.class, () -> redeem("redeem_request_1",1L,1));
        assertEquals(100,value("SELECT integral FROM yshop_user WHERE id=1")); assertEquals(5,value("SELECT stock FROM yshop_score_product WHERE id=1"));
        assertEquals(0,value("SELECT COUNT(*) FROM yshop_score_offline_redemption")); assertEquals(2,value("SELECT COUNT(*) FROM yshop_member_point_log"));
    }
    @Test void concurrentLastGiftOnlyRedeemsOnce() throws Exception {
        sql.update("UPDATE yshop_score_product SET stock=1 WHERE id=1");
        var start = new CountDownLatch(1); var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> { start.await(); return redeem("last_gift_one",1L,1); });
            var second = pool.submit(() -> { start.await(); return redeem("last_gift_two",2L,1); });
            start.countDown(); int success = 0;
            for (var result : List.of(first,second)) { try { result.get(); success++; } catch (ExecutionException ex) { assertInstanceOf(RuntimeException.class,ex.getCause()); } }
            assertEquals(1,success); assertEquals(0,value("SELECT stock FROM yshop_score_product WHERE id=1"));
            assertEquals(180,value("SELECT SUM(integral) FROM yshop_user")); assertEquals(1,value("SELECT COUNT(*) FROM yshop_score_offline_redemption"));
        } finally { pool.shutdownNow(); }
    }
    @Test void simultaneousDeliverAndCancelHaveOnlyOneFinalState() throws Exception {
        Long id = redeem("redeem_request_1",1L,1); var start = new CountDownLatch(1); var pool=Executors.newFixedThreadPool(2);
        try {
            var first=pool.submit(() -> { start.await(); return tx.execute(s -> { service.deliver(id,9L); return true; }); });
            var second=pool.submit(() -> { start.await(); return tx.execute(s -> { service.cancel(id,"取消",false,true,9L); return true; }); });
            start.countDown(); int success=0;
            for(var result:List.of(first,second)) { try { result.get(); success++; } catch(ExecutionException ex) { assertInstanceOf(RuntimeException.class,ex.getCause()); } }
            assertEquals(1,success); long state=value("SELECT status FROM yshop_score_offline_redemption");
            assertEquals(state==1 ? 80 : 100,value("SELECT integral FROM yshop_user WHERE id=1"));
            assertEquals(state==1 ? 4 : 5,value("SELECT stock FROM yshop_score_product WHERE id=1"));
        } finally { pool.shutdownNow(); }
    }
}

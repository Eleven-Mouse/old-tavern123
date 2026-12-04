package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.benefit.*;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.*;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class MemberGiftChoiceTransactionTest {
    JdbcTemplate sql;
    TransactionTemplate transaction;
    MemberBatchGiftApiImpl gifts;
    MemberGiftMapper sources;
    MemberUserMapper users;

    @BeforeEach void setup() throws Exception {
        javax.sql.DataSource database;
        if (Boolean.getBoolean("codex.member.mysql")) {
            database = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                    "jdbc:mysql://127.0.0.1:33376/codex_member_repair_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai", "root", "");
        } else {
            var memory = new JdbcDataSource();
            memory.setURL("jdbc:h2:mem:gift-choice-" + UUID.randomUUID() + ";MODE=MySQL;NON_KEYWORDS=VALUE;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000");
            database = memory;
        }
        sql = new JdbcTemplate(database); transaction = new TransactionTemplate(new DataSourceTransactionManager(database));
        if (Boolean.getBoolean("codex.member.mysql")) {
            assertEquals("codex_member_repair_test", sql.queryForObject("SELECT DATABASE()", String.class));
            assertEquals(33376, sql.queryForObject("SELECT @@port", Integer.class));
            assertTrue(sql.queryForObject("SELECT @@datadir", String.class).replace('\\', '/').endsWith("/tmp/member-repair-mysql/data/"));
            for (var table : List.of("yshop_member_gift", "yshop_member_batch_gift_usage", "yshop_user", "yshop_member_benefit_log")) sql.execute("DROP TABLE IF EXISTS " + table);
        }
        var config = new MybatisConfiguration(); var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(database); factory.setConfiguration(config); var sf = factory.getObject();
        for (var type : List.of(MemberGiftMapper.class, MemberBatchGiftUsageMapper.class, MemberUserMapper.class, MemberBenefitLogMapper.class)) config.addMapper(type);
        for (var type : List.of(MemberGiftDO.class, MemberBatchGiftUsageDO.class, MemberUserDO.class, MemberBenefitLogDO.class)) createTable(type);
        sql.execute("ALTER TABLE yshop_user ADD COLUMN gift_remain decimal(18,2) NOT NULL DEFAULT 0");
        sql.execute("CREATE UNIQUE INDEX uk_gift_batch_source ON yshop_member_batch_gift_usage(batch_id,gift_id)");
        sql.execute("CREATE INDEX idx_batch_gift_order ON yshop_member_batch_gift_usage(order_id,member_id)");
        sql.execute("CREATE INDEX idx_gift_member ON yshop_member_gift(member_id)");
        sql.execute("CREATE UNIQUE INDEX uk_gift_request ON yshop_member_gift(request_id)");
        var session = new SqlSessionTemplate(sf); sources = session.getMapper(MemberGiftMapper.class); users = session.getMapper(MemberUserMapper.class);
        gifts = new MemberBatchGiftApiImpl(sources, session.getMapper(MemberBatchGiftUsageMapper.class), users, session.getMapper(MemberBenefitLogMapper.class));
        users.insert(MemberUserDO.builder().id(1L).status(0).build());
        users.insert(MemberUserDO.builder().id(2L).status(0).build());
        sql.update("UPDATE yshop_user SET gift_remain=10.00 WHERE id=1");
        var source = new MemberGiftDO().setId(7L).setMemberId(1L).setAmount(new BigDecimal("10.00"))
                .setRemainAmount(new BigDecimal("10.00")).setStatus(0).setExpireTime(LocalDateTime.now().plusDays(1).withNano(0));
        sources.insert(source);
    }
    void createTable(Class<?> type) {
        var info = TableInfoHelper.getTableInfo(type); var columns = new StringBuilder("id bigint AUTO_INCREMENT PRIMARY KEY");
        for (var field : info.getFieldList()) {
            var t = field.getPropertyType();
            String sqlType = t == BigDecimal.class ? "decimal(18,2)" : t == LocalDateTime.class ? "timestamp" : t == LocalDate.class ? "date"
                    : t == Long.class ? "bigint" : t == Integer.class || t == Boolean.class ? "int" : "varchar(255)";
            columns.append(", ").append(field.getColumn()).append(" ").append(sqlType);
            if (field.getProperty().equals("deleted")) columns.append(" DEFAULT 0");
        }
        sql.execute("CREATE TABLE " + info.getTableName() + "(" + columns + ")");
    }
    BigDecimal amount(String query) { return sql.queryForObject(query, BigDecimal.class); }

    @Test void otherMemberCannotConsumeAndExpiredGiftIsNotUsable() {
        assertEquals(0, transaction.execute(s -> gifts.consume(2L, 2L, 2L, BigDecimal.TEN)).signum());
        sql.update("UPDATE yshop_member_gift SET expire_time=?", LocalDateTime.now().minusSeconds(1));
        assertEquals(0, transaction.execute(s -> gifts.consume(1L, 2L, 2L, BigDecimal.TEN)).signum());
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_member_batch_gift_usage", Integer.class));
    }
    @Test void duplicateAndConcurrentUseCannotExceedGiftAndRollbackRestoresAllWrites() throws Exception {
        assertThrows(IllegalStateException.class, () -> transaction.execute(s -> {
            gifts.consume(1L, 2L, 20L, new BigDecimal("8.00")); throw new IllegalStateException("模拟订单失败");
        }));
        assertEquals(new BigDecimal("10.00"), amount("SELECT remain_amount FROM yshop_member_gift WHERE id=7"));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_member_benefit_log", Integer.class));
        var start = new CountDownLatch(1); var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> { start.await(); return transaction.execute(s -> gifts.consume(1L, 2L, 20L, new BigDecimal("8.00"))); });
            var second = pool.submit(() -> { start.await(); return transaction.execute(s -> gifts.consume(1L, 3L, 30L, new BigDecimal("8.00"))); });
            start.countDown(); BigDecimal a = first.get(15, TimeUnit.SECONDS), b = second.get(15, TimeUnit.SECONDS);
            assertEquals(new BigDecimal("10.00"), a.add(b));
            assertEquals(new BigDecimal("0.00"), amount("SELECT remain_amount FROM yshop_member_gift WHERE id=7"));
            assertEquals(a, transaction.execute(s -> gifts.consume(1L, 2L, 20L, new BigDecimal("8.00"))));
            assertEquals(new BigDecimal("10.00"), amount("SELECT SUM(amount) FROM yshop_member_batch_gift_usage"));
            assertEquals(new BigDecimal("0.00"), amount("SELECT gift_remain FROM yshop_user WHERE id=1"));
        } finally { pool.shutdownNow(); }
    }
    @Test void partialAndFullCancellationReturnOriginalSourceOnceWithoutExtendingExpiry() {
        LocalDateTime expiry = sources.selectById(7L).getExpireTime();
        transaction.execute(s -> gifts.consume(1L, 2L, 20L, new BigDecimal("8.00")));
        transaction.execute(s -> gifts.retain(1L, 2L, 20L, new BigDecimal("3.00"), 9L));
        transaction.execute(s -> gifts.retain(1L, 2L, 20L, new BigDecimal("3.00"), 9L));
        assertEquals(new BigDecimal("7.00"), amount("SELECT remain_amount FROM yshop_member_gift WHERE id=7"));
        sql.update("UPDATE yshop_member_gift SET expire_time=?", LocalDateTime.now().minusDays(1).withNano(0));
        sql.update("UPDATE yshop_member_batch_gift_usage SET expire_time=(SELECT expire_time FROM yshop_member_gift WHERE id=7)");
        transaction.execute(s -> gifts.retain(1L, 2L, 20L, BigDecimal.ZERO, 9L));
        transaction.execute(s -> gifts.retain(1L, 2L, 20L, BigDecimal.ZERO, 9L));
        assertEquals(new BigDecimal("10.00"), amount("SELECT remain_amount FROM yshop_member_gift WHERE id=7"));
        assertEquals(2, sources.selectById(7L).getStatus());
        assertTrue(sources.selectById(7L).getExpireTime().isBefore(expiry));
        assertTrue(sources.selectActiveByMemberId(1L).isEmpty());
        assertEquals(new BigDecimal("0.00"), amount("SELECT gift_remain FROM yshop_user WHERE id=1"));
        assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_member_benefit_log WHERE benefit_type=6", Integer.class));
    }
    @Test void cancellationOnOneTableAndConsumptionOnAnotherKeepLedgerAndAvailableAmountEqual() throws Exception {
        transaction.execute(s -> gifts.consume(1L, 2L, 20L, new BigDecimal("8.00")));
        var start = new CountDownLatch(1); var pool = Executors.newFixedThreadPool(2);
        try {
            var refund = pool.submit(() -> { start.await(); return transaction.execute(s -> gifts.retain(1L, 2L, 20L, new BigDecimal("3.00"), 9L)); });
            var spend = pool.submit(() -> { start.await(); return transaction.execute(s -> gifts.consume(1L, 3L, 30L, new BigDecimal("8.00"))); });
            start.countDown(); assertEquals(new BigDecimal("3.00"), refund.get(15, TimeUnit.SECONDS));
            var expected = new BigDecimal("7.00").subtract(spend.get(15, TimeUnit.SECONDS));
            assertEquals(expected, amount("SELECT remain_amount FROM yshop_member_gift WHERE id=7"));
            assertEquals(expected, amount("SELECT gift_remain FROM yshop_user WHERE id=1"));
            assertEquals(new BigDecimal("10.00"), expected.add(amount("SELECT SUM(amount-returned_amount) FROM yshop_member_batch_gift_usage")));
        } finally { pool.shutdownNow(); }
    }
    @Test void duplicateGrantAndTransactionFailureCannotCreateExtraEntitlement() throws Exception {
        var grant = new co.yixiang.yshop.module.member.service.benefit.MemberGiftServiceImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(grant, "memberGiftMapper", sources);
        org.springframework.test.util.ReflectionTestUtils.setField(grant, "memberUserMapper", users);
        var request = new co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberGiftCreateReqVO();
        request.setMemberId(1L); request.setRequestId("concurrent-grant-request"); request.setSource(2);
        request.setAmount(new BigDecimal("3.00")); request.setReason("合成测试赠送"); request.setExpireTime(LocalDateTime.now().plusDays(2).withNano(0));
        assertThrows(IllegalStateException.class, () -> transaction.execute(s -> { grant.createGift(request); throw new IllegalStateException("模拟登记失败"); }));
        assertEquals(new BigDecimal("10.00"), amount("SELECT gift_remain FROM yshop_user WHERE id=1"));
        var start = new CountDownLatch(1); var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> { start.await(); return transaction.execute(s -> grant.createGift(request)); });
            var second = pool.submit(() -> { start.await(); return transaction.execute(s -> grant.createGift(request)); });
            start.countDown(); assertEquals(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
            assertEquals(2, sql.queryForObject("SELECT COUNT(*) FROM yshop_member_gift", Integer.class));
            assertEquals(new BigDecimal("13.00"), amount("SELECT gift_remain FROM yshop_user WHERE id=1"));
        } finally { pool.shutdownNow(); }
    }
}

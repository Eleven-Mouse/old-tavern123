package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.module.member.controller.admin.operation.MemberOperationReqVO;
import co.yixiang.yshop.module.member.dal.dataobject.operation.*;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.*;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.operation.*;
import co.yixiang.yshop.module.member.dal.mysql.benefit.*;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.h2.jdbcx.JdbcDataSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class MemberOperationTransactionTest {
    JdbcTemplate sql;
    TransactionTemplate tx;
    MemberPointService points;
    MemberOperationService operations;
    MemberQualificationMapper qualifications;
    MemberTagCatalogService catalog;
    SqlSessionTemplate session;

    @BeforeEach void setup() throws Exception {
        var local = new JdbcDataSource();
        local.setURL("jdbc:h2:mem:operation-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000;NON_KEYWORDS=VALUE");
        javax.sql.DataSource source = Boolean.getBoolean("codex.operation.mysql")
                ? new org.springframework.jdbc.datasource.DriverManagerDataSource("jdbc:mysql://127.0.0.1:33377/codex_member_operation_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai", "root", "") : local;
        sql = new JdbcTemplate(source); tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        if (Boolean.getBoolean("codex.operation.mysql")) {
            assertEquals("codex_member_operation_test", sql.queryForObject("SELECT DATABASE()", String.class));
            assertEquals(33377, sql.queryForObject("SELECT @@port", Integer.class));
            assertTrue(sql.queryForObject("SELECT @@datadir", String.class).replace('\\','/').endsWith("/tmp/member-operation/mysql-data/"));
            for (String table : List.of("yshop_member_performance", "yshop_user", "yshop_member_point_log", "yshop_member_operation", "yshop_member_qualification", "yshop_member_tag", "yshop_member_level", "yshop_member_benefit_config", "yshop_member_drink_grant", "yshop_member_gift", "yshop_member_tag_definition", "yshop_member_tag_definition_log")) sql.execute("DROP TABLE IF EXISTS " + table);
        }
        var config = new MybatisConfiguration(); var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(source); factory.setConfiguration(config);
        var sf = factory.getObject();
        for (var mapper : List.of(MemberUserMapper.class, MemberPointLogMapper.class, MemberOperationMapper.class, MemberQualificationMapper.class,
                MemberTagMapper.class, MemberTagDefinitionMapper.class, MemberTagDefinitionLogMapper.class, MemberLevelMapper.class, MemberBenefitConfigMapper.class, MemberDrinkGrantMapper.class, MemberGiftMapper.class, MemberPerformanceMapper.class)) config.addMapper(mapper);
        session = new SqlSessionTemplate(sf);
        for (var type : List.of(MemberUserDO.class, MemberPointLogDO.class, MemberOperationDO.class, MemberQualificationDO.class,
                MemberTagDO.class, MemberTagDefinitionDO.class, MemberTagDefinitionLogDO.class, MemberLevelDO.class, MemberBenefitConfigDO.class, MemberDrinkGrantDO.class, MemberGiftDO.class, MemberPerformanceDO.class)) table(type);
        sql.execute("ALTER TABLE yshop_user ADD COLUMN gift_remain decimal(18,2) DEFAULT 0");
        sql.execute("CREATE UNIQUE INDEX uk_point_request ON yshop_member_point_log(request_id)");
        sql.execute("CREATE UNIQUE INDEX uk_operation_request ON yshop_member_operation(request_id)");
        sql.update("INSERT INTO yshop_user(id,status,integral,nickname) VALUES(1,0,100,'会员甲'),(2,0,0,'会员乙')");
        sql.update("INSERT INTO yshop_member_level(id,name,discount) VALUES(1,'VIP',0.9)");
        sql.update("INSERT INTO yshop_member_benefit_config(id,name,benefit_type,status,drink_product_id) VALUES(1,'指定赠饮',2,1,20)");
        sql.execute("CREATE UNIQUE INDEX uk_tag_scope ON yshop_member_tag_definition(name, customer_visible)");
        sql.execute("CREATE UNIQUE INDEX uk_member_tag_definition ON yshop_member_tag(member_id, definition_id)");
        sql.update("INSERT INTO yshop_member_tag_definition(id,name,customer_visible,enabled,version) VALUES(1,'内部服务',0,1,0),(2,'少甜',1,1,0),(3,'常客',0,1,0),(4,'已停用',0,0,0)");
        sql.update("INSERT INTO yshop_member_tag(member_id,definition_id,tag,customer_visible) VALUES(1,1,'内部服务',0),(1,2,'少甜',1)");
        var json = new ObjectMapper().registerModule(new JavaTimeModule());
        points = new MemberPointService(); inject(points, "users", MemberUserMapper.class); inject(points, "logs", MemberPointLogMapper.class); ReflectionTestUtils.setField(points, "json", json);
        var gifts = new MemberGiftServiceImpl(); inject(gifts, "memberUserMapper", MemberUserMapper.class); inject(gifts, "memberGiftMapper", MemberGiftMapper.class);
        operations = new MemberOperationService();
        inject(operations, "users", MemberUserMapper.class); inject(operations, "operations", MemberOperationMapper.class); inject(operations, "qualifications", MemberQualificationMapper.class);
        inject(operations, "levels", MemberLevelMapper.class); inject(operations, "tags", MemberTagMapper.class); inject(operations, "configs", MemberBenefitConfigMapper.class); inject(operations, "drinks", MemberDrinkGrantMapper.class);
        inject(operations, "pointLogs", MemberPointLogMapper.class); inject(operations, "giftMapper", MemberGiftMapper.class);
        inject(operations, "performance", MemberPerformanceMapper.class);
        ReflectionTestUtils.setField(operations, "customerOwner", org.mockito.Mockito.mock(co.yixiang.yshop.module.order.api.attribution.CustomerOwnerApi.class));
        ReflectionTestUtils.setField(operations, "points", points); ReflectionTestUtils.setField(operations, "gifts", gifts); ReflectionTestUtils.setField(operations, "json", json);
        qualifications = session.getMapper(MemberQualificationMapper.class);
        catalog = new MemberTagCatalogService();
        inject(catalog, "definitions", MemberTagDefinitionMapper.class); inject(catalog, "definitionLogs", MemberTagDefinitionLogMapper.class);
        inject(catalog, "tags", MemberTagMapper.class); inject(catalog, "qualifications", MemberQualificationMapper.class); inject(catalog, "operations", MemberOperationMapper.class);
        ReflectionTestUtils.setField(catalog, "points", points);
        ReflectionTestUtils.setField(catalog, "json", json);
    }
    void inject(Object target, String name, Class<?> type) { ReflectionTestUtils.setField(target, name, session.getMapper(type)); }
    void table(Class<?> type) {
        var info = TableInfoHelper.getTableInfo(type); var columns = new StringBuilder("id bigint AUTO_INCREMENT PRIMARY KEY");
        for (var field : info.getFieldList()) {
            var t = field.getPropertyType(); String sqlType = t == BigDecimal.class ? "decimal(18,4)" : t == LocalDateTime.class ? "timestamp" : t == LocalDate.class ? "date"
                    : t == Long.class ? "bigint" : t == Integer.class || t == Boolean.class ? "int" : List.of("payload", "beforePayload", "allocations").contains(field.getProperty()) ? "text" : "varchar(255)";
            columns.append(", ").append(field.getColumn()).append(" ").append(sqlType);
            if (field.getProperty().equals("deleted")) columns.append(" DEFAULT 0");
        }
        sql.execute("CREATE TABLE " + info.getTableName() + "(" + columns + ")");
    }
    MemberOperationReqVO request() {
        var req = new MemberOperationReqVO(); req.setMemberId(1L); req.setRequestId("opening_request_1"); req.setAction("OPEN"); req.setVersion(0);
        req.setLevelId(1L); req.setDiscount(new BigDecimal("0.88")); req.setPermanent(false); req.setExpireTime(LocalDateTime.now().plusDays(30));
        req.setPaidAmount(new BigDecimal("199")); req.setReceipt("商户凭证引用"); req.setReceiptConfirmed(true);
        req.setGiftAmount(new BigDecimal("20")); req.setGiftExpireTime(LocalDateTime.now().plusDays(20)); req.setPoints(50L); req.setPointsExpireTime(LocalDateTime.now().plusDays(25).withNano(0));
        req.setDrinkConfigId(1L); req.setDrinkQuantity(2); req.setDrinkExpireTime(LocalDateTime.now().plusDays(10)); req.setReason("开通赠送");
        req.setTags(List.of("内部服务")); req.setPublicTags(List.of("少甜")); return req;
    }
    void activateOpening() {
        tx.execute(s -> { points.prepareHistory(1L); return null; });
        Long lot = sql.queryForObject("SELECT id FROM yshop_member_point_log WHERE request_id='opening_1'", Long.class);
        tx.execute(s -> { points.setExpiry(1L, lot, LocalDateTime.now().plusDays(2).withNano(0), "核对历史积分", 9L); return null; });
    }
    long value(String query) { return sql.queryForObject(query, Long.class); }

    @Test void openingIsAtomicAndSameRequestNeverGrantsTwice() {
        var req = request(); Long id = tx.execute(s -> operations.submit(req, 9L));
        assertEquals(id, tx.execute(s -> operations.submit(req, 9L)));
        assertEquals(150, value("SELECT integral FROM yshop_user WHERE id=1"));
        assertEquals(1, value("SELECT COUNT(*) FROM yshop_member_operation")); assertEquals(1, value("SELECT COUNT(*) FROM yshop_member_gift"));
        assertEquals(2, value("SELECT remaining FROM yshop_member_drink_grant"));
        assertEquals(List.of("少甜"), operations.get(1L, true).get("tags")); assertFalse(operations.get(1L, true).containsKey("internalTags"));
        req.setPoints(99L); assertThrows(RuntimeException.class, () -> tx.execute(s -> operations.submit(req, 9L)));
        assertEquals(150, value("SELECT integral FROM yshop_user WHERE id=1"));
    }
    @Test void failureAfterAllWritesRollsBackQualificationGiftPointsAndAudit() {
        assertThrows(IllegalStateException.class, () -> tx.execute(s -> { operations.submit(request(), 9L); throw new IllegalStateException("模拟故障"); }));
        for (String table : List.of("yshop_member_operation", "yshop_member_qualification", "yshop_member_gift", "yshop_member_point_log", "yshop_member_drink_grant")) assertEquals(0, value("SELECT COUNT(*) FROM " + table));
        assertEquals(100, value("SELECT integral FROM yshop_user WHERE id=1"));
        assertEquals(2, value("SELECT COUNT(*) FROM yshop_member_tag"));
    }
    @Test void sourceAllocationRefundAndRevocationCannotCreatePoints() {
        activateOpening();
        Long grant = tx.execute(s -> points.grant(1L, 50, "grant_request_1", "人工赠送", null, 9L, LocalDateTime.now().plusDays(10).withNano(0)));
        Long debit = tx.execute(s -> points.consume(1L, 120, "redeem_request_1", "兑换", 9L));
        assertEquals(debit, tx.execute(s -> points.consume(1L, 120, "redeem_request_1", "兑换", 9L)));
        assertThrows(RuntimeException.class, () -> tx.execute(s -> { points.revoke(1L, grant, 40, "revoke_request_1", "误赠", 9L); return null; }));
        tx.execute(s -> { points.revoke(1L, grant, 30, "revoke_request_2", "误赠", 9L); return null; });
        tx.execute(s -> { points.refund(1L, debit, "refund_request_1", "撤销兑礼", 9L); return null; });
        tx.execute(s -> { points.refund(1L, debit, "refund_request_1", "撤销兑礼", 9L); return null; });
        assertThrows(RuntimeException.class, () -> tx.execute(s -> { points.refund(1L, debit, "refund_request_2", "再次返还", 9L); return null; }));
        assertEquals(120, value("SELECT integral FROM yshop_user WHERE id=1"));
        assertEquals(120, value("SELECT SUM(remaining) FROM yshop_member_point_log WHERE member_id=1"));
    }
    @Test void concurrentConsumptionSucceedsOnceAndOtherMemberCannotRefund() throws Exception {
        activateOpening();
        var start = new CountDownLatch(1); var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> { start.await(); return tx.execute(s -> points.consume(1L, 80, "concurrent_1", "兑换", 9L)); });
            var second = pool.submit(() -> { start.await(); return tx.execute(s -> points.consume(1L, 80, "concurrent_2", "兑换", 9L)); });
            start.countDown(); int success = 0; Long debit = null;
            for (var future : List.of(first, second)) { try { debit = future.get(); success++; } catch (ExecutionException expected) { assertInstanceOf(RuntimeException.class, expected.getCause()); } }
            assertEquals(1, success); assertEquals(20, value("SELECT integral FROM yshop_user WHERE id=1"));
            Long used = debit;
            assertThrows(RuntimeException.class, () -> tx.execute(s -> { points.refund(2L, used, "invalid_refund", "越权返还", 9L); return null; }));
        } finally { pool.shutdownNow(); }
    }
    @Test void staleVersionRejectedAndSwitchToPermanentClearsOldExpiry() {
        var req = request(); tx.execute(s -> operations.submit(req, 9L));
        req.setRequestId("adjust_request_2"); req.setAction("ADJUST"); req.setPoints(0L); req.setGiftAmount(BigDecimal.ZERO); req.setDrinkQuantity(0); req.setPaidAmount(BigDecimal.ZERO); req.setPermanent(true);
        assertThrows(RuntimeException.class, () -> tx.execute(s -> operations.submit(req, 9L)));
        req.setVersion(1); tx.execute(s -> operations.submit(req, 9L));
        assertNull(qualifications.selectById(1L).getExpireTime());
        var q = qualifications.selectById(1L); q.setExpireTime(LocalDateTime.now().minusSeconds(1)); qualifications.updateById(q);
        assertEquals(BigDecimal.ONE, operations.get(1L, true).get("discount")); assertEquals(150, value("SELECT integral FROM yshop_user WHERE id=1"));
    }
    @Test void invalidHistoricalFractionIsRejectedRatherThanTruncated() {
        sql.update("UPDATE yshop_user SET integral=1.25 WHERE id=1");
        assertThrows(RuntimeException.class, () -> tx.execute(s -> points.grant(1L, 10, "fraction_request", "赠送", null, 9L, LocalDateTime.now().plusDays(10).withNano(0))));
        assertEquals(0, value("SELECT COUNT(*) FROM yshop_member_point_log"));
    }
    @Test void refundRecordsActualAmountAndRevokesUnusedBenefitsExactlyOnce() {
        Long original = tx.execute(s -> operations.submit(request(), 9L));
        var req = new co.yixiang.yshop.module.member.controller.admin.operation.MemberOperationController.Refund(original, 1, "refund_request_1",
                new BigDecimal("99"), "商户退款凭证", true, true, true, "双方确认处理");
        Long refund = tx.execute(s -> operations.refund(req, 9L));
        assertEquals(refund, tx.execute(s -> operations.refund(req, 9L)));
        assertEquals(100, value("SELECT integral FROM yshop_user WHERE id=1"));
        assertEquals(0, value("SELECT gift_remain FROM yshop_user WHERE id=1"));
        assertEquals(0, value("SELECT remaining FROM yshop_member_drink_grant"));
        assertEquals(3, value("SELECT status FROM yshop_member_gift"));
        assertEquals("普通会员", operations.get(1L, true).get("levelName"));
        assertEquals(2, value("SELECT COUNT(*) FROM yshop_member_operation"));
    }
    @Test void partialRefundsPreserveOwnerAndCannotExceedActualReceipt() {
        var owner = (co.yixiang.yshop.module.order.api.attribution.CustomerOwnerApi) ReflectionTestUtils.getField(operations, "customerOwner");
        org.mockito.Mockito.when(owner.findOwner(1L)).thenReturn(new co.yixiang.yshop.module.order.api.attribution.CustomerOwnerApi.Owner(1L, 3L, "员工甲"));
        Long original = tx.execute(s -> operations.submit(request(), 9L));
        var first = new co.yixiang.yshop.module.member.controller.admin.operation.MemberOperationController.Refund(original, 1, "partial_refund_1", new BigDecimal("50"), "凭证1", true, false, false, "部分退款");
        var second = new co.yixiang.yshop.module.member.controller.admin.operation.MemberOperationController.Refund(original, 2, "partial_refund_2", new BigDecimal("149"), "凭证2", true, false, false, "剩余退款");
        Long id = tx.execute(s -> operations.refund(first, 9L));
        assertEquals(id, tx.execute(s -> operations.refund(first, 9L)));
        assertEquals(0, operations.refundRemaining(original).compareTo(new BigDecimal("149")));
        tx.execute(s -> operations.refund(second, 9L));
        assertEquals(3, value("SELECT COUNT(*) FROM yshop_member_performance WHERE employee_id=3"));
        assertEquals(0, sql.queryForObject("SELECT SUM(amount) FROM yshop_member_performance", BigDecimal.class).compareTo(BigDecimal.ZERO));
        var excess = new co.yixiang.yshop.module.member.controller.admin.operation.MemberOperationController.Refund(original, 3, "partial_refund_3", BigDecimal.ONE, "凭证3", true, false, false, "超额退款");
        assertThrows(RuntimeException.class, () -> tx.execute(s -> operations.refund(excess, 9L)));
    }
    @Test void performanceBusinessDateUsesSixAmAcrossMonthBoundary() {
        assertEquals(LocalDate.of(2026, 10, 30), MemberOperationService.performanceBusinessDate(LocalDateTime.of(2026, 10, 31, 5, 59, 59)));
        assertEquals(LocalDate.of(2026, 10, 31), MemberOperationService.performanceBusinessDate(LocalDateTime.of(2026, 10, 31, 6, 0)));
        assertEquals(LocalDate.of(2026, 10, 31), MemberOperationService.performanceBusinessDate(LocalDateTime.of(2026, 11, 1, 5, 59, 59)));
        assertEquals(LocalDate.of(2026, 11, 1), MemberOperationService.performanceBusinessDate(LocalDateTime.of(2026, 11, 1, 6, 0)));
    }

    @Test void unboundOpeningNeverAcquiresOwnerOnRetryOrRefund() {
        var opening = request();
        Long original = tx.execute(s -> operations.submit(opening, 9L));
        var owner = (co.yixiang.yshop.module.order.api.attribution.CustomerOwnerApi) ReflectionTestUtils.getField(operations, "customerOwner");
        org.mockito.Mockito.when(owner.findOwner(1L)).thenReturn(new co.yixiang.yshop.module.order.api.attribution.CustomerOwnerApi.Owner(1L, 3L, "员工甲"));
        tx.execute(s -> operations.submit(opening, 9L));
        var refund = new co.yixiang.yshop.module.member.controller.admin.operation.MemberOperationController.Refund(original, 1, "unbound_refund_1", BigDecimal.ONE, "凭证", true, false, false, "退款");
        tx.execute(s -> operations.refund(refund, 9L));
        assertEquals(2, value("SELECT COUNT(*) FROM yshop_member_performance WHERE employee_id IS NULL"));
    }
    @Test void simultaneousRefundsCannotExceedReceipt() throws Exception {
        Long original = tx.execute(s -> operations.submit(request(), 9L));
        var first = new co.yixiang.yshop.module.member.controller.admin.operation.MemberOperationController.Refund(original, 1, "refund_race_1", new BigDecimal("150"), "凭证1", true, false, false, "退款");
        var second = new co.yixiang.yshop.module.member.controller.admin.operation.MemberOperationController.Refund(original, 1, "refund_race_2", new BigDecimal("150"), "凭证2", true, false, false, "退款");
        var start = new CountDownLatch(1); var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> { start.await(); return tx.execute(s -> operations.refund(first, 9L)); });
            var b = pool.submit(() -> { start.await(); return tx.execute(s -> operations.refund(second, 9L)); });
            start.countDown(); int successes = 0;
            for (var task : List.of(a, b)) { try { task.get(15, TimeUnit.SECONDS); successes++; } catch (ExecutionException expected) { assertInstanceOf(RuntimeException.class, expected.getCause()); } }
            assertEquals(1, successes);
            assertEquals(2, value("SELECT COUNT(*) FROM yshop_member_performance"));
            assertEquals(0, sql.queryForObject("SELECT SUM(amount) FROM yshop_member_performance", BigDecimal.class).compareTo(new BigDecimal("49")));
        } finally { pool.shutdownNow(); }
    }
    @Test void usedGiftBlocksAutomaticRevocationAndRollsBackRefundRecord() {
        Long original = tx.execute(s -> operations.submit(request(), 9L));
        sql.update("UPDATE yshop_member_gift SET remain_amount=10"); sql.update("UPDATE yshop_user SET gift_remain=10 WHERE id=1");
        var req = new co.yixiang.yshop.module.member.controller.admin.operation.MemberOperationController.Refund(original, 1, "refund_request_1",
                BigDecimal.ZERO, "", false, true, true, "撤销未用权益");
        assertThrows(RuntimeException.class, () -> tx.execute(s -> operations.refund(req, 9L)));
        assertEquals(1, value("SELECT COUNT(*) FROM yshop_member_operation"));
        assertEquals(1, value("SELECT COUNT(*) FROM yshop_member_performance"));
        assertEquals(150, value("SELECT integral FROM yshop_user WHERE id=1"));
        assertEquals(1, qualifications.selectById(1L).getVersion());
    }
    @Test void pointGrantRequiresFutureExpiryAndRetryCannotChangeIt() {
        var req = request(); req.setPointsExpireTime(null);
        assertThrows(RuntimeException.class, () -> tx.execute(s -> operations.submit(req, 9L)));
        assertEquals(0, value("SELECT COUNT(*) FROM yshop_member_operation"));
        req.setPointsExpireTime(LocalDateTime.now().minusSeconds(1));
        assertThrows(RuntimeException.class, () -> tx.execute(s -> operations.submit(req, 9L)));
        req.setPointsExpireTime(LocalDateTime.now().plusDays(10).withNano(0));
        Long id = tx.execute(s -> operations.submit(req, 9L));
        assertEquals(id, tx.execute(s -> operations.submit(req, 9L)));
        req.setPointsExpireTime(req.getPointsExpireTime().plusDays(1));
        assertThrows(RuntimeException.class, () -> tx.execute(s -> operations.submit(req, 9L)));
    }

    @Test void historicalPointsRemainPendingUntilIndividualExpiryIsConfirmed() {
        assertEquals(0L, operations.get(1L, true).get("points"));
        assertEquals(100L, operations.get(1L, true).get("pendingPoints"));
        assertThrows(RuntimeException.class, () -> tx.execute(s -> points.consume(1L, 1, "pending_redeem", "兑换", 9L)));
        tx.execute(s -> { points.prepareHistory(1L); return null; });
        Long lot = sql.queryForObject("SELECT id FROM yshop_member_point_log WHERE request_id='opening_1'", Long.class);
        var expiry = LocalDateTime.now().plusDays(10).withNano(0);
        assertThrows(RuntimeException.class, () -> tx.execute(s -> { points.setExpiry(2L, lot, expiry, "越权来源", 9L); return null; }));
        tx.execute(s -> { points.setExpiry(1L, lot, expiry, "核对确认", 9L); return null; });
        tx.execute(s -> { points.setExpiry(1L, lot, expiry, "核对确认", 9L); return null; });
        assertEquals(100L, operations.get(1L, true).get("points"));
        assertEquals(0L, operations.get(1L, true).get("pendingPoints"));
        assertEquals(1, value("SELECT COUNT(*) FROM yshop_member_point_log"));
        assertEquals(9, value("SELECT expiry_operator_id FROM yshop_member_point_log WHERE id=" + lot));
        assertThrows(RuntimeException.class, () -> tx.execute(s -> { points.setExpiry(1L, lot, expiry.plusDays(1), "修改期限", 9L); return null; }));
        tx.execute(s -> points.consume(1L, 100, "history_used_all", "兑换", 9L));
        tx.execute(s -> { points.setExpiry(1L, lot, expiry, "核对确认", 9L); return null; });
        assertEquals(0L, operations.get(1L, true).get("points"));
    }

    @Test void consumesEarliestExpiryAndReturningExpiredPointsCannotReactivateThem() {
        var early = LocalDateTime.now().plusDays(2).withNano(0);
        var late = early.plusDays(5);
        Long lateId = tx.execute(s -> points.grant(1L, 40, "later_grant", "较晚到期", null, 9L, late));
        Long earlyId = tx.execute(s -> points.grant(1L, 30, "earlier_grant", "先到期", null, 9L, early));
        Long debit = tx.execute(s -> points.consume(1L, 35, "expiry_redeem", "兑换", 9L));
        assertEquals(0, value("SELECT remaining FROM yshop_member_point_log WHERE id=" + earlyId));
        assertEquals(35, value("SELECT remaining FROM yshop_member_point_log WHERE id=" + lateId));
        sql.update("UPDATE yshop_member_point_log SET expire_time=? WHERE id=?", LocalDateTime.now().minusSeconds(1), earlyId);
        tx.execute(s -> { points.refund(1L, debit, "expiry_refund", "撤销", 9L); return null; });
        tx.execute(s -> { points.refund(1L, debit, "expiry_refund", "撤销", 9L); return null; });
        assertEquals(40L, operations.get(1L, true).get("points"));
        assertEquals(100L, operations.get(1L, true).get("pendingPoints"));
        assertEquals(140, value("SELECT integral FROM yshop_user WHERE id=1"));
        assertEquals(1, value("SELECT COUNT(*) FROM yshop_member_point_log WHERE allocations='EXPIRE'"));
        assertEquals(140, value("SELECT SUM(remaining) FROM yshop_member_point_log WHERE member_id=1"));
    }

    @Test void pastExpiryCannotBeRedeemedEvenWithoutScheduledTask() {
        Long grant = tx.execute(s -> points.grant(1L, 30, "expire_grant", "赠送", null, 9L, LocalDateTime.now().plusDays(1).withNano(0)));
        sql.update("UPDATE yshop_member_point_log SET expire_time=? WHERE id=?", LocalDateTime.now().minusSeconds(1), grant);
        assertEquals(0L, operations.get(1L, true).get("points"));
        assertThrows(RuntimeException.class, () -> tx.execute(s -> points.consume(1L, 1, "expired_redeem", "兑换", 9L)));
        tx.execute(s -> points.grant(1L, 10, "new_after_expiry", "新赠送", null, 9L, LocalDateTime.now().plusDays(2).withNano(0)));
        assertEquals(110, value("SELECT integral FROM yshop_user WHERE id=1"));
        assertEquals(1, value("SELECT COUNT(*) FROM yshop_member_point_log WHERE allocations='EXPIRE'"));
    }

    @Test void concurrentExpiryConfirmationDoesNotGrantTwice() throws Exception {
        tx.execute(s -> { points.prepareHistory(1L); return null; });
        Long lot = sql.queryForObject("SELECT id FROM yshop_member_point_log WHERE request_id='opening_1'", Long.class);
        var expiry = LocalDateTime.now().plusDays(10).withNano(0);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> tx.execute(s -> { points.setExpiry(1L, lot, expiry, "确认期限", 9L); return null; }));
            var second = pool.submit(() -> tx.execute(s -> { points.setExpiry(1L, lot, expiry, "确认期限", 9L); return null; }));
            first.get(); second.get();
            assertEquals(100L, operations.get(1L, true).get("points"));
            assertEquals(1, value("SELECT COUNT(*) FROM yshop_member_point_log"));
        } finally { pool.shutdownNow(); }
    }

    @Test void retryFromBeforeExpiryUpgradeReturnsExistingResultWithoutGrantingAgain() {
        var req = request(); req.setPoints(0L); req.setPointsExpireTime(null);
        Long id = tx.execute(s -> operations.submit(req, 9L));
        String payload = sql.queryForObject("SELECT payload FROM yshop_member_operation WHERE id=?", String.class, id);
        sql.update("UPDATE yshop_member_operation SET payload=? WHERE id=?", payload.replace(",\"pointsExpireTime\":null", ""), id);
        assertEquals(id, tx.execute(s -> operations.submit(req, 9L)));
        assertEquals(1, value("SELECT COUNT(*) FROM yshop_member_operation"));
    }

    @Test void disabledAccountCanReceiveReturnButCannotRedeemAgain() {
        activateOpening();
        Long debit=tx.execute(s -> points.consume(1L,20,"disabled_redeem","兑换",9L));
        sql.update("UPDATE yshop_user SET status=1 WHERE id=1");
        tx.execute(s -> { points.refund(1L,debit,"disabled_refund","返还",9L); return null; });
        assertEquals(100,value("SELECT integral FROM yshop_user WHERE id=1"));
        assertThrows(RuntimeException.class,()->tx.execute(s -> points.consume(1L,20,"disabled_again","兑换",9L)));
    }
    @Test void independentOperationPreservesLabelsAndLegacyCannotChangeThem() {
        var req = request(); req.setTags(List.of()); req.setPublicTags(List.of());
        assertThrows(RuntimeException.class, () -> tx.execute(s -> operations.submit(req, 9L)));
        Long id = tx.execute(s -> operations.submitIndependent(req, 9L));
        assertEquals(id, tx.execute(s -> operations.submitIndependent(req, 9L)));
        assertEquals(2, value("SELECT COUNT(*) FROM yshop_member_tag WHERE member_id=1"));
        assertEquals(List.of("少甜"), operations.get(1L, true).get("tags"));
    }
    @Test void legacySuccessfulRetryStillResolvesAfterLabelsChange() {
        var req = request(); Long id = tx.execute(s -> operations.submit(req, 9L));
        tx.execute(s -> { catalog.bind(binding(1, "tag_change_1", List.of(3L)), 9L); return null; });
        assertEquals(id, tx.execute(s -> operations.submit(req, 9L)));
        assertEquals(List.of("常客"), operations.get(1L, false).get("tags"));
        assertEquals(150, value("SELECT integral FROM yshop_user WHERE id=1"));
    }
    co.yixiang.yshop.module.member.controller.admin.benefit.MemberTagController.Bind binding(int version, String key, List<Long> ids) {
        return new co.yixiang.yshop.module.member.controller.admin.benefit.MemberTagController.Bind(1L, version, key, ids,
                ids.stream().distinct().collect(java.util.stream.Collectors.toMap(id -> id, id -> 0)));
    }
    @Test void tagBindingIsIdempotentAndStaleVersionCannotOverwrite() {
        var req = binding(0, "tag_bind_1", List.of(2L, 3L));
        tx.execute(s -> { catalog.bind(req, 9L); return null; });
        tx.execute(s -> { catalog.bind(req, 9L); return null; });
        assertEquals(1, qualifications.selectById(1L).getVersion());
        assertEquals(1, value("SELECT COUNT(*) FROM yshop_member_operation WHERE action='TAGS'"));
        assertEquals(List.of(2L, 3L), catalog.selection(1L).tagIds());
        assertThrows(RuntimeException.class, () -> tx.execute(s -> { catalog.bind(binding(0, "tag_stale_1", List.of()), 9L); return null; }));
        assertThrows(RuntimeException.class, () -> tx.execute(s -> { catalog.bind(binding(1, "tag_bind_1", List.of()), 9L); return null; }));
        tx.execute(s -> { catalog.bind(binding(1, "tag_clear_1", List.of()), 9L); return null; });
        assertEquals(0, value("SELECT COUNT(*) FROM yshop_member_tag WHERE member_id=1"));
    }
    @Test void disabledOrMissingTagsCannotBeAddedButExistingDisabledTagsCanRemain() {
        assertThrows(RuntimeException.class, () -> tx.execute(s -> { catalog.bind(binding(0, "tag_disabled", List.of(4L)), 9L); return null; }));
        assertThrows(RuntimeException.class, () -> tx.execute(s -> { catalog.bind(binding(0, "tag_missing_1", List.of(999L)), 9L); return null; }));
        sql.update("UPDATE yshop_member_tag_definition SET enabled=0 WHERE id=1");
        tx.execute(s -> { catalog.bind(binding(0, "tag_keep_1", List.of(1L, 3L)), 9L); return null; });
        assertEquals(2, value("SELECT COUNT(*) FROM yshop_member_tag WHERE member_id=1"));
    }
    @Test void definitionRenameIsAuditedAndUsedVisibilityCannotChange() {
        var req = new co.yixiang.yshop.module.member.controller.admin.benefit.MemberTagController.Save(1L,"重点服务",false,true,0);
        tx.execute(s -> catalog.save(req, 9L));
        assertEquals(List.of("重点服务", "少甜"), operations.get(1L, false).get("tags"));
        assertEquals(List.of("少甜"), operations.get(1L, true).get("tags"));
        assertEquals(1, value("SELECT COUNT(*) FROM yshop_member_tag_definition_log"));
        assertThrows(RuntimeException.class, () -> tx.execute(s -> catalog.save(req, 9L)));
        var expose = new co.yixiang.yshop.module.member.controller.admin.benefit.MemberTagController.Save(1L,"重点服务",true,true,1);
        assertThrows(RuntimeException.class, () -> tx.execute(s -> catalog.save(expose, 9L)));
        assertEquals(1, value("SELECT COUNT(*) FROM yshop_member_tag_definition_log"));
        var duplicate = new co.yixiang.yshop.module.member.controller.admin.benefit.MemberTagController.Save(null,"常客",false,true,0);
        assertThrows(RuntimeException.class, () -> tx.execute(s -> catalog.save(duplicate, 9L)));
    }
    @Test void bindingFailureRollsBackTagsVersionAndAudit() {
        assertThrows(RuntimeException.class, () -> tx.execute(s -> { catalog.bind(binding(0, "tag_rollback_1", List.of(3L)), 9L); throw new IllegalStateException(); }));
        assertNull(qualifications.selectById(1L));
        assertEquals(2, value("SELECT COUNT(*) FROM yshop_member_tag WHERE member_id=1"));
        assertEquals(0, value("SELECT COUNT(*) FROM yshop_member_operation"));
    }
    @Test void definitionChangeCannotSilentlyAlterTheSelectedVisibility() {
        var request = binding(0, "tag_catalog_stale", List.of(3L));
        var change = new co.yixiang.yshop.module.member.controller.admin.benefit.MemberTagController.Save(3L, "常客", true, true, 0);
        tx.execute(s -> catalog.save(change, 9L));
        assertThrows(RuntimeException.class, () -> tx.execute(s -> { catalog.bind(request, 9L); return null; }));
        assertEquals(2, value("SELECT COUNT(*) FROM yshop_member_tag WHERE member_id=1"));
    }
    @Test void concurrentTagEditsOnlyOneCanSave() throws Exception {
        var start = new CountDownLatch(1); var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> { start.await(); return tx.execute(s -> { catalog.bind(binding(0, "tag_race_1", List.of(3L)), 9L); return true; }); });
            var second = pool.submit(() -> { start.await(); return tx.execute(s -> { catalog.bind(binding(0, "tag_race_2", List.of(2L)), 9L); return true; }); });
            start.countDown(); int success = 0;
            for (var future : List.of(first, second)) { try { future.get(); success++; } catch (ExecutionException expected) { assertInstanceOf(RuntimeException.class, expected.getCause()); } }
            assertEquals(1, success); assertEquals(1, qualifications.selectById(1L).getVersion());
        } finally { pool.shutdownNow(); }
    }

}

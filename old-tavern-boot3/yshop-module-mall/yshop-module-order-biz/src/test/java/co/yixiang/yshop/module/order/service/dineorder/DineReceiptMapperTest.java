package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.DineReceiptQueryVO;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.DineReceiptRespVO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.DineReceiptMapper;
import jakarta.validation.Validation;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DineReceiptMapperTest {
    private SqlSession session;
    private DineReceiptMapper mapper;
    private DineReceiptQueryVO query;

    @BeforeEach
    void setup() throws SQLException {
        JdbcDataSource database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:receipts-" + UUID.randomUUID() + ";MODE=MySQL");
        Configuration configuration = new Configuration(new Environment("test", new JdbcTransactionFactory(), database));
        configuration.addMapper(DineReceiptMapper.class);
        session = new SqlSessionFactoryBuilder().build(configuration).openSession(true);
        mapper = session.getMapper(DineReceiptMapper.class);
        try (var sql = session.getConnection().createStatement()) {
            sql.execute("""
                    CREATE TABLE yshop_store_order (
                        id bigint PRIMARY KEY, order_id varchar(64), shop_id bigint, shop_name varchar(64),
                        table_code varchar(32), pay_type varchar(32), payable_amount decimal(10,2), pay_price decimal(10,2),
                        create_time timestamp, pay_time timestamp, pay_offline_time timestamp, pay_offline_operator_id bigint,
                        dine_type int DEFAULT 1, paid int DEFAULT 1, order_state int DEFAULT 70,
                        deleted int DEFAULT 0, is_system_del int DEFAULT 0
                    )
                    """);
        }
        query = new DineReceiptQueryVO();
        query.setStartTime(LocalDateTime.of(2026, 10, 19, 0, 0));
        query.setEndTime(LocalDateTime.of(2026, 10, 19, 23, 59, 59));
    }

    @AfterEach
    void close() { if (session != null) session.close(); }

    private void receipt(long id, long shopId, String channel, String snapshot, String oldAmount) throws SQLException {
        try (PreparedStatement insert = session.getConnection().prepareStatement("""
                INSERT INTO yshop_store_order(id, order_id, shop_id, shop_name, table_code, pay_type,
                    payable_amount, pay_price, create_time, pay_time, pay_offline_time, pay_offline_operator_id)
                VALUES (?, ?, ?, '旧约酒馆', 'A1', ?, ?, ?, '2026-10-18 23:50:00', ?, ?, 8)
                """)) {
            insert.setLong(1, id); insert.setString(2, "D" + id); insert.setLong(3, shopId); insert.setString(4, channel);
            insert.setBigDecimal(5, snapshot == null ? null : new BigDecimal(snapshot));
            insert.setBigDecimal(6, new BigDecimal(oldAmount));
            LocalDateTime paidAt = LocalDateTime.of(2026, 10, 19, 0, 5).plusMinutes(id);
            insert.setObject(7, "offline".equals(channel) ? null : paidAt);
            insert.setObject(8, "offline".equals(channel) ? paidAt : null);
            insert.executeUpdate();
        }
    }

    @Test
    void crossMidnightReceipt_shouldUsePaymentTimeAndFrozenAmount() throws SQLException {
        receipt(1, 1, "offline", "28.00", "99.00");
        List<DineReceiptRespVO> rows = mapper.selectRows(query, 1L, true, 0);
        assertEquals(1, rows.size());
        assertEquals(new BigDecimal("28.00"), rows.get(0).getAmount());
        assertEquals("结账快照", rows.get(0).getAmountSource());
        assertEquals(8L, rows.get(0).getOperatorId());
        assertEquals(1L, mapper.selectSummary(query, 1L).getCount());
        assertEquals(new BigDecimal("28.00"), mapper.selectSummary(query, 1L).getAmount());
        query.setStartTime(LocalDateTime.of(2026, 10, 18, 0, 0));
        query.setEndTime(LocalDateTime.of(2026, 10, 18, 23, 59, 59));
        assertTrue(mapper.selectRows(query, 1L, false, 0).isEmpty());
    }

    @Test
    void onlySettledDineReceipts_shouldBeIncludedEvenWhenOrderHidden() throws SQLException {
        for (int id = 1; id <= 6; id++) receipt(id, 1, "offline", "10.00", "10.00");
        try (var sql = session.getConnection().createStatement()) {
            sql.executeUpdate("UPDATE yshop_store_order SET is_system_del = 1 WHERE id = 1");
            sql.executeUpdate("UPDATE yshop_store_order SET paid = 0 WHERE id = 2");
            sql.executeUpdate("UPDATE yshop_store_order SET order_state = 60 WHERE id = 3");
            sql.executeUpdate("UPDATE yshop_store_order SET dine_type = 0 WHERE id = 4");
            sql.executeUpdate("UPDATE yshop_store_order SET deleted = 1 WHERE id = 5");
            sql.executeUpdate("UPDATE yshop_store_order SET pay_type = 'online_pending_weixin' WHERE id = 6");
        }
        assertEquals(List.of("D1"), mapper.selectRows(query, 1L, false, 0).stream().map(DineReceiptRespVO::getOrderId).toList());
        assertEquals(1L, mapper.selectSummary(query, 1L).getCount());
    }

    @Test
    void shopFilter_shouldApplyToPageExportAndSummary() throws SQLException {
        receipt(1, 1, "weixin", "10.00", "99.00");
        receipt(2, 2, "alipay", "20.00", "99.00");
        assertEquals(1, mapper.selectRows(query, 1L, true, 0).size());
        assertEquals(1, mapper.selectRows(query, 1L, false, 0).size());
        assertEquals(new BigDecimal("10.00"), mapper.selectSummary(query, 1L).getAmount());
        assertEquals(2L, mapper.selectSummary(query, 0L).getCount());
    }

    @Test
    void channelSummary_shouldCoverAllMatchesRatherThanCurrentPage() throws SQLException {
        receipt(1, 1, "offline", "10.00", "99.00");
        receipt(2, 1, "weixin", "20.00", "99.00");
        receipt(3, 1, "alipay", "30.00", "99.00");
        query.setPageSize(1);
        assertEquals("D3", mapper.selectRows(query, 1L, true, 0).get(0).getOrderId());
        assertEquals("D2", mapper.selectRows(query, 1L, true, 1).get(0).getOrderId());
        assertEquals(3, mapper.selectRows(query, 1L, false, 0).size());
        var summary = mapper.selectSummary(query, 1L);
        assertEquals(3L, summary.getCount());
        assertEquals(new BigDecimal("60.00"), summary.getAmount());
        assertEquals(new BigDecimal("10.00"), summary.getOfflineAmount());
        assertEquals(new BigDecimal("20.00"), summary.getWechatAmount());
        assertEquals(new BigDecimal("30.00"), summary.getAlipayAmount());
        query.setPayType("weixin");
        assertEquals(1L, mapper.selectSummary(query, 1L).getCount());
        assertNull(mapper.selectRows(query, 1L, false, 0).get(0).getOperatorId());
    }

    @Test
    void legacyReceipt_shouldMarkAmountSourceAndBindSearchParameters() throws SQLException {
        receipt(1, 1, "weixin", null, "12.50");
        var row = mapper.selectRows(query, 1L, false, 0).get(0);
        assertEquals("历史支付金额", row.getAmountSource());
        assertEquals(new BigDecimal("12.50"), row.getAmount());
        query.setOrderId("D1' OR 1=1 --");
        assertTrue(mapper.selectRows(query, 1L, false, 0).isEmpty());
        assertEquals(0, mapper.selectSummary(query, 1L).getAmount().signum());
    }

    @Test
    void reversedDatesAndUnsupportedChannel_shouldFailValidation() {
        query.setEndTime(query.getStartTime().minusMinutes(1));
        query.setPayType("yue");
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertEquals(2, factory.getValidator().validate(query).size());
        }
    }
}

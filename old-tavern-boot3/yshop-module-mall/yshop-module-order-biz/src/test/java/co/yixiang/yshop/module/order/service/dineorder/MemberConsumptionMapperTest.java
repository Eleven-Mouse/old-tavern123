package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.dal.mysql.storeorder.MemberConsumptionMapper;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class MemberConsumptionMapperTest {
    private SqlSession session;
    private MemberConsumptionMapper mapper;

    @BeforeEach
    void setup() throws SQLException {
        var database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:member-consumption-" + UUID.randomUUID() + ";MODE=MySQL");
        var configuration = new Configuration(new Environment("test", new JdbcTransactionFactory(), database));
        configuration.addMapper(MemberConsumptionMapper.class);
        session = new SqlSessionFactoryBuilder().build(configuration).openSession(true);
        mapper = session.getMapper(MemberConsumptionMapper.class);
        try (var sql = session.getConnection().createStatement()) {
            sql.execute("""
                CREATE TABLE yshop_store_order (
                    id bigint PRIMARY KEY, dine_model int, uid bigint, order_id varchar(64), shop_name varchar(64), table_code varchar(32),
                    dine_type int DEFAULT 1, paid int DEFAULT 1, order_state int DEFAULT 70, deleted int DEFAULT 0,
                    is_system_del int DEFAULT 0, pay_type varchar(32) DEFAULT 'offline',
                    payable_amount decimal(10,2), pay_price decimal(10,2) DEFAULT 99,
                    pay_offline_time timestamp DEFAULT '2026-10-19 12:00:00', pay_time timestamp,
                    deduction_price decimal(10,2), gift_amount decimal(10,2), coupon_price decimal(10,2), voucher_amount decimal(10,2)
                )
                """);
            sql.execute("CREATE TABLE yshop_dine_order_batch(id bigint PRIMARY KEY,order_id bigint,member_id bigint,payable_amount decimal(10,2),discount_rate decimal(8,6),manual_discount decimal(10,2),gift_amount decimal(10,2),coupon_amount decimal(10,2))");
            sql.execute("CREATE TABLE yshop_store_order_cart_info (id bigint PRIMARY KEY, oid bigint, number int, price decimal(10,2), batch_id bigint)");
        }
    }

    @AfterEach void close() { if (session != null) session.close(); }

    private void order(long id, long memberId, String amount) throws SQLException {
        try (var insert = session.getConnection().prepareStatement("INSERT INTO yshop_store_order (id, uid, order_id, payable_amount) VALUES (?, ?, ?, ?)")) {
            insert.setLong(1, id); insert.setLong(2, memberId); insert.setString(3, "D" + id);
            insert.setBigDecimal(4, amount == null ? null : new BigDecimal(amount)); insert.executeUpdate();
        }
    }

    @Test
    void onlyMembersSettledDineOrders_shouldBeVisible() throws SQLException {
        for (int id = 1; id <= 9; id++) order(id, 1, "10.00");
        try (var sql = session.getConnection().createStatement()) {
            sql.executeUpdate("UPDATE yshop_store_order SET is_system_del = 1 WHERE id = 1");
            sql.executeUpdate("UPDATE yshop_store_order SET uid = 2 WHERE id = 2");
            sql.executeUpdate("UPDATE yshop_store_order SET uid = 0 WHERE id = 3");
            sql.executeUpdate("UPDATE yshop_store_order SET paid = 0 WHERE id = 4");
            sql.executeUpdate("UPDATE yshop_store_order SET order_state = 60 WHERE id = 5");
            sql.executeUpdate("UPDATE yshop_store_order SET dine_type = 0 WHERE id = 6");
            sql.executeUpdate("UPDATE yshop_store_order SET deleted = 1 WHERE id = 7");
            sql.executeUpdate("UPDATE yshop_store_order SET pay_type = 'online_pending_weixin' WHERE id = 8");
            sql.executeUpdate("UPDATE yshop_store_order SET order_state = -10 WHERE id = 9");
        }
        assertEquals(1, mapper.count(1L));
        assertEquals("D1", mapper.selectRows(1L, 10, 0).get(0).getOrderNo());
        assertEquals(0, mapper.count(0L));
    }

    @Test
    void cupCount_shouldIncludeFreeGiftsButExcludeRefundedQuantities() throws SQLException {
        order(1, 1, "0.00");
        try (var sql = session.getConnection().createStatement()) {
            sql.executeUpdate("INSERT INTO yshop_store_order_cart_info(id,oid,number,price) VALUES (1,1,3,20), (2,1,1,0), (3,1,0,20), (4,1,-1,20), (5,2,9,20)");
            sql.executeUpdate("UPDATE yshop_store_order SET gift_amount = 10, coupon_price = 5 WHERE id = 1");
        }
        var row = mapper.selectRows(1L, 10, 0).get(0);
        assertEquals(4L, row.getCupCount());
        assertEquals(new BigDecimal("0.00"), row.getPaidAmount());
        assertEquals("结账快照", row.getAmountSource());
        assertEquals(new BigDecimal("10.00"), row.getPromotionAmount());
        assertEquals(new BigDecimal("5.00"), row.getCouponAmount());
    }

    @Test
    void sharedMainOrderReportsOnlyTheMembersOwnBatches() throws SQLException {
        order(1,0,"94.00");
        try(var sql=session.getConnection().createStatement()) {
            sql.executeUpdate("UPDATE yshop_store_order SET dine_model=2 WHERE id=1");
            sql.executeUpdate("INSERT INTO yshop_dine_order_batch VALUES(11,1,1,24,0.8,1,4,3),(12,1,2,70,1,0,0,0)");
            sql.executeUpdate("INSERT INTO yshop_store_order_cart_info VALUES(1,1,2,20,11),(2,1,1,70,12)");
        }
        assertEquals(1,mapper.count(1L));assertEquals(1,mapper.count(2L));assertEquals(0,mapper.count(0L));
        var one=mapper.selectRows(1L,10,0).get(0);var two=mapper.selectRows(2L,10,0).get(0);
        assertEquals(new BigDecimal("24.00"),one.getPaidAmount());assertEquals(new BigDecimal("70.00"),two.getPaidAmount());
        assertEquals(2L,one.getCupCount());assertEquals(1L,two.getCupCount());
        assertEquals(new BigDecimal("9.00"),one.getDiscountAmount());assertEquals(new BigDecimal("4.00"),one.getPromotionAmount());
        assertEquals(new BigDecimal("3.00"),one.getCouponAmount());
    }

    @Test
    void legacyOrder_shouldUseStoredPaymentAmountAndOnlinePaidTime() throws SQLException {
        order(1, 1, null);
        try (var sql = session.getConnection().createStatement()) {
            sql.executeUpdate("UPDATE yshop_store_order SET pay_type = 'weixin', pay_offline_time = NULL, pay_time = '2026-10-19 13:00:00' WHERE id = 1");
        }
        var row = mapper.selectRows(1L, 10, 0).get(0);
        assertEquals(new BigDecimal("99.00"), row.getPaidAmount());
        assertEquals("历史支付金额", row.getAmountSource());
        assertEquals(LocalDateTime.of(2026, 10, 19, 13, 0), row.getConsumedAt());
        assertEquals(0L, row.getCupCount());
    }

    @Test
    void pagination_shouldBeStableAndCountAllMatchingOrders() throws SQLException {
        for (int id = 1; id <= 3; id++) order(id, 1, "10.00");
        order(4, 2, "20.00");
        assertEquals(3, mapper.count(1L));
        assertEquals("D3", mapper.selectRows(1L, 1, 0).get(0).getOrderNo());
        assertEquals("D2", mapper.selectRows(1L, 1, 1).get(0).getOrderNo());
        assertTrue(mapper.selectRows(1L, 1, 3).isEmpty());
    }
}

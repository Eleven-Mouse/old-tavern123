package co.yixiang.yshop.module.voucher.service;

import co.yixiang.yshop.module.voucher.dal.mysql.VoucherOrderMapper;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class VoucherSettlementLockTest {
    @Test
    void paymentFreezesVoucherCancellationAndNormalCancellationIncrementsVersion() {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:voucher-lock-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var sql = new JdbcTemplate(db);
        sql.execute("CREATE TABLE yshop_store_order(id bigint PRIMARY KEY,dine_type int,paid int,deleted int,order_state int,pay_type varchar(64),voucher_amount decimal(12,2),state_version int)");
        sql.update("INSERT INTO yshop_store_order VALUES(1,1,0,0,60,'table_checkout_offline',20,2),(2,1,0,0,60,'online_pending_table_weixin',20,2),(3,1,0,0,50,'offline',20,2),(4,1,1,0,70,'weixin',20,2)");
        var config = new Configuration(new Environment("test", new JdbcTransactionFactory(), db));
        config.addMapper(VoucherOrderMapper.class);
        try (var session = new SqlSessionFactoryBuilder().build(config).openSession(true)) {
            var mapper = session.getMapper(VoucherOrderMapper.class);
            for (long id : new long[]{1, 2, 4}) {
                assertEquals(0, mapper.countUnsettledDineOrder(id));
                assertEquals(0, mapper.subtractVoucherAmount(id, BigDecimal.TEN));
            }
            assertEquals(1, mapper.countUnsettledDineOrder(3L));
            assertEquals(1, mapper.subtractVoucherAmount(3L, BigDecimal.TEN));
            assertEquals(3, sql.queryForObject("SELECT state_version FROM yshop_store_order WHERE id=3", Integer.class));
            assertEquals(new BigDecimal("10.00"), sql.queryForObject("SELECT voucher_amount FROM yshop_store_order WHERE id=3", BigDecimal.class));
        }
    }
}

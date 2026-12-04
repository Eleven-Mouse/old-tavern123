package co.yixiang.yshop.module.voucher.service;

import co.yixiang.yshop.module.voucher.controller.vo.VoucherCheckReqVO;
import co.yixiang.yshop.module.voucher.dal.mysql.VoucherCheckMapper;
import co.yixiang.yshop.module.voucher.dal.mysql.VoucherOrderMapper;
import co.yixiang.yshop.module.voucher.dal.mysql.VoucherRedeemLogMapper;
import co.yixiang.yshop.module.voucher.platform.DouyinVoucherPlatform;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VoucherPendingTransactionTest {
    private JdbcTemplate sql;
    private VoucherService service;
    private VoucherRedeemLogMapper logs;

    @BeforeEach
    void setup() throws Exception {
        var database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:voucher-pending-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        sql = new JdbcTemplate(database);
        String audit = ", creator varchar(64), create_time timestamp DEFAULT CURRENT_TIMESTAMP, updater varchar(64), update_time timestamp, deleted int DEFAULT 0";
        sql.execute("CREATE TABLE yshop_store_order (id bigint PRIMARY KEY, dine_type int, order_state int, paid int, deleted int DEFAULT 0, total_price decimal(10,2), deduction_price decimal(10,2), coupon_price decimal(10,2), voucher_amount decimal(10,2), gift_amount decimal(10,2), table_code varchar(20), pay_type varchar(64), shop_id bigint)");
        sql.execute("CREATE TABLE yshop_voucher_check (id bigint PRIMARY KEY, voucher_code varchar(64) UNIQUE, platform varchar(20), product_name varchar(100), voucher_amount decimal(10,2), used_amount decimal(10,2), status int, order_id bigint, table_code varchar(20), checker_id bigint, check_time timestamp, verify_status int, verify_time timestamp, expire_time timestamp, cancel_reason varchar(200), import_batch_no varchar(32), version int" + audit + ")");
        sql.execute("CREATE TABLE yshop_voucher_redeem_log (id bigint PRIMARY KEY, voucher_check_id bigint, order_id bigint, table_session_id bigint, action int, amount decimal(10,2), before_status int, after_status int, operator_id bigint, reason varchar(200), platform_request_id varchar(64) UNIQUE" + audit + ")");
        sql.update("INSERT INTO yshop_store_order (id,dine_type,order_state,paid,total_price,deduction_price,coupon_price,voucher_amount,gift_amount) VALUES (11,1,50,0,100,10,5,0,20)");
        var configuration = new MybatisConfiguration();
        var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(database); factory.setConfiguration(configuration);
        var sessionFactory = factory.getObject();
        configuration.addMapper(VoucherCheckMapper.class); configuration.addMapper(VoucherRedeemLogMapper.class);
        configuration.addMapper(VoucherOrderMapper.class);
        var session = new SqlSessionTemplate(sessionFactory);
        logs = session.getMapper(VoucherRedeemLogMapper.class);
        var target = new VoucherServiceImpl();
        ReflectionTestUtils.setField(target, "checkMapper", session.getMapper(VoucherCheckMapper.class));
        ReflectionTestUtils.setField(target, "logMapper", logs);
        ReflectionTestUtils.setField(target, "orderMapper", session.getMapper(VoucherOrderMapper.class));
        ReflectionTestUtils.setField(target, "platforms", List.of(new DouyinVoucherPlatform()));
        var proxy = new ProxyFactory(target);
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(database), new AnnotationTransactionAttributeSource()));
        service = (VoucherService) proxy.getProxy();
    }

    @Test
    void precheckThenPendingRetry_shouldNotChangeOrderOrSuccessfulRedemptionStats() {
        var pre = request("pre-1");
        assertEquals(5, service.preCheck(pre, 3L).getStatus());
        var pending = service.check(request("pending-1"), 3L);
        var retry = service.check(request("pending-1"), 3L);
        assertEquals(pending.getId(), retry.getId()); assertEquals(5, pending.getAction());
        assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_voucher_redeem_log WHERE action=5", Integer.class));
        assertEquals(new BigDecimal("0.00"), amount("SELECT voucher_amount FROM yshop_store_order WHERE id=11"));
        assertEquals(new BigDecimal("20.00"), amount("SELECT gift_amount FROM yshop_store_order WHERE id=11"));
        assertEquals(new BigDecimal("0.00"), amount("SELECT used_amount FROM yshop_voucher_check"));
        assertEquals(5, sql.queryForObject("SELECT status FROM yshop_voucher_check", Integer.class));
        assertEquals(0, logs.selectRedeemCount()); assertEquals(0, logs.selectRedeemAmount().signum());
    }

    @Test
    void amountExceedingDiscountedPayable_shouldRollbackNewVoucherAndLog() {
        var request = request("too-much"); request.setAmount(new BigDecimal("65.01"));
        assertThrows(RuntimeException.class, () -> service.check(request, 3L));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_voucher_check", Integer.class));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_voucher_redeem_log", Integer.class));
        assertEquals(new BigDecimal("0.00"), amount("SELECT voucher_amount FROM yshop_store_order WHERE id=11"));
    }

    @Test
    void logInsertFailure_shouldRollbackVoucherCreation() {
        sql.execute("ALTER TABLE yshop_voucher_redeem_log ADD CONSTRAINT reject_pending CHECK (action<>5)");
        assertThrows(RuntimeException.class, () -> service.check(request("failed-log"), 3L));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_voucher_check", Integer.class));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_voucher_redeem_log", Integer.class));
    }

    private VoucherCheckReqVO request(String key) {
        var req = new VoucherCheckReqVO(); req.setVoucherCode("DY-test"); req.setPlatform("auto");
        req.setOrderId(11L); req.setAmount(new BigDecimal("20.00")); req.setRequestId(key); return req;
    }

    private BigDecimal amount(String query) { return sql.queryForObject(query, BigDecimal.class); }
}

package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.dal.mysql.benefit.*;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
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
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MemberGiftReturnTransactionTest {
    private JdbcTemplate sql;
    private TransactionTemplate transaction;
    private MemberPromotionGiftReturnApi returns;
    private MemberPromotionGiftApiImpl consumption;

    @BeforeEach
    void setup() throws Exception {
        var database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:gift-return-" + UUID.randomUUID() + ";MODE=MySQL;NON_KEYWORDS=VALUE;DB_CLOSE_DELAY=-1");
        sql = new JdbcTemplate(database);
        String audit = ", creator varchar(64), create_time timestamp DEFAULT CURRENT_TIMESTAMP, updater varchar(64), update_time timestamp, deleted int DEFAULT 0";
        sql.execute("CREATE TABLE yshop_user (id bigint PRIMARY KEY, gift_remain decimal(10,2))");
        sql.execute("CREATE TABLE yshop_member_gift (id bigint PRIMARY KEY, member_id bigint, request_id varchar(64), amount decimal(10,2), remain_amount decimal(10,2), source int, benefit_config_id bigint, grant_date date, reason varchar(200), expire_time timestamp, status int, reminded int" + audit + ")");
        sql.execute("CREATE TABLE yshop_member_gift_usage (id bigint AUTO_INCREMENT PRIMARY KEY, member_id bigint, order_id bigint, gift_id bigint, amount decimal(10,2), expire_time timestamp" + audit + ", UNIQUE(order_id,gift_id))");
        sql.execute("CREATE TABLE yshop_member_gift_return (id bigint AUTO_INCREMENT PRIMARY KEY, member_id bigint, order_id bigint, amount decimal(10,2), usable_amount decimal(10,2), expired_amount decimal(10,2), status int, reason varchar(200), operator_id bigint" + audit + ", UNIQUE(order_id))");
        sql.execute("CREATE TABLE yshop_member_benefit_log (id bigint AUTO_INCREMENT PRIMARY KEY, member_id bigint, benefit_type int, order_id bigint, benefit_config_id bigint, drink_redeem_order_id bigint, value varchar(64), operator_id bigint, remark varchar(200), create_time timestamp DEFAULT CURRENT_TIMESTAMP)");
        sql.update("INSERT INTO yshop_user VALUES (1,0)");
        sql.update("INSERT INTO yshop_member_gift (id,member_id,amount,remain_amount,expire_time,status) VALUES (3,1,10,0,DATEADD('DAY',3,CURRENT_TIMESTAMP),1)");
        sql.update("INSERT INTO yshop_member_gift_usage (member_id,order_id,gift_id,amount,expire_time) SELECT 1,2,3,5,expire_time FROM yshop_member_gift WHERE id=3");

        var configuration = new MybatisConfiguration();
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(database); factory.setConfiguration(configuration);
        var sessionFactory = factory.getObject();
        configuration.addMapper(MemberGiftMapper.class); configuration.addMapper(MemberGiftUsageMapper.class);
        configuration.addMapper(MemberGiftReturnMapper.class); configuration.addMapper(MemberBenefitLogMapper.class);
        configuration.addMapper(MemberUserMapper.class);
        var session = new SqlSessionTemplate(sessionFactory);
        var target = new MemberPromotionGiftReturnApiImpl();
        ReflectionTestUtils.setField(target, "giftMapper", session.getMapper(MemberGiftMapper.class));
        ReflectionTestUtils.setField(target, "usageMapper", session.getMapper(MemberGiftUsageMapper.class));
        ReflectionTestUtils.setField(target, "returnMapper", session.getMapper(MemberGiftReturnMapper.class));
        ReflectionTestUtils.setField(target, "logMapper", session.getMapper(MemberBenefitLogMapper.class));
        ReflectionTestUtils.setField(target, "memberUserMapper", session.getMapper(MemberUserMapper.class));
        var manager = new DataSourceTransactionManager(database);
        transaction = new TransactionTemplate(manager);
        var proxy = new ProxyFactory(target);
        proxy.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
        returns = (MemberPromotionGiftReturnApi) proxy.getProxy();
        consumption = new MemberPromotionGiftApiImpl();
        ReflectionTestUtils.setField(consumption, "memberGiftMapper", session.getMapper(MemberGiftMapper.class));
        ReflectionTestUtils.setField(consumption, "memberGiftUsageMapper", session.getMapper(MemberGiftUsageMapper.class));
        ReflectionTestUtils.setField(consumption, "memberBenefitLogMapper", session.getMapper(MemberBenefitLogMapper.class));
        ReflectionTestUtils.setField(consumption, "memberUserMapper", session.getMapper(MemberUserMapper.class));
    }

    @Test
    void repeatedReturn_shouldBeBlockedByDatabaseUniqueKey() {
        returns.returnForCancellation(1L, 2L, new BigDecimal("5.00"), 9L);
        returns.returnForCancellation(1L, 2L, new BigDecimal("5.00"), 9L);
        assertEquals(new BigDecimal("5.00"), amount("SELECT remain_amount FROM yshop_member_gift WHERE id=3"));
        assertEquals(new BigDecimal("5.00"), amount("SELECT gift_remain FROM yshop_user WHERE id=1"));
        assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_member_benefit_log", Integer.class));
    }

    @Test
    void enclosingCancellationFailure_shouldRollbackGiftAggregateClaimAndAudit() {
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            returns.returnForCancellation(1L, 2L, new BigDecimal("5.00"), 9L);
            throw new IllegalStateException("模拟取消事务后续失败");
        }));
        assertEquals(new BigDecimal("0.00"), amount("SELECT remain_amount FROM yshop_member_gift WHERE id=3"));
        assertEquals(new BigDecimal("0.00"), amount("SELECT gift_remain FROM yshop_user WHERE id=1"));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_member_gift_return", Integer.class));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_member_benefit_log", Integer.class));
    }

    @Test
    void consumptionFailure_shouldRollbackSourceAndAllocationTogether() {
        sql.update("UPDATE yshop_member_gift SET remain_amount=10,status=0 WHERE id=3");
        sql.update("UPDATE yshop_user SET gift_remain=10 WHERE id=1");
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            consumption.consumeForOrder(1L, 8L, new BigDecimal("4.00"));
            throw new IllegalStateException("模拟下单事务后续失败");
        }));
        assertEquals(new BigDecimal("10.00"), amount("SELECT remain_amount FROM yshop_member_gift WHERE id=3"));
        assertEquals(new BigDecimal("10.00"), amount("SELECT gift_remain FROM yshop_user WHERE id=1"));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_member_gift_usage WHERE order_id=8", Integer.class));
    }

    private BigDecimal amount(String query) { return sql.queryForObject(query, BigDecimal.class); }
}

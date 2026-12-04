package co.yixiang.yshop.module.order.service.attribution;

import co.yixiang.yshop.module.order.dal.mysql.attribution.MemberPerformanceQueryMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class MemberPerformanceQueryTest {
    @Test void reportFiltersShopEmployeeAndRefundDateWhileKeepingOriginalDate() throws Exception {
        var ds = new JdbcDataSource(); ds.setURL("jdbc:h2:mem:performance-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE yshop_member_performance(id BIGINT,operation_id BIGINT,source_operation_id BIGINT,member_id BIGINT,shop_id BIGINT,employee_id BIGINT,employee_name VARCHAR(100),amount DECIMAL(10,2),business_date DATE)");
        jdbc.update("INSERT INTO yshop_member_performance VALUES (1,10,10,1,1,3,'员工甲',200,'2026-10-01'),(2,11,10,1,1,3,'员工甲',-50,'2026-11-01'),(3,12,12,2,1,4,'员工乙',100,'2026-11-01'),(4,13,13,3,2,3,'员工甲',100,'2026-11-01')");
        var config = new MybatisConfiguration(); config.setMapUnderscoreToCamelCase(true); config.addMapper(MemberPerformanceQueryMapper.class);
        var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(ds); factory.setConfiguration(config);
        var mapper = new SqlSessionTemplate(factory.getObject()).getMapper(MemberPerformanceQueryMapper.class);
        var rows = mapper.list(1L, 3L, LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"));
        assertEquals(1, rows.size()); assertEquals(11L, rows.get(0).operationId());
        assertEquals(0, rows.get(0).amount().compareTo(new BigDecimal("-50")));
        assertEquals("员工甲", rows.get(0).employeeName());
        assertEquals(LocalDate.parse("2026-10-01"), rows.get(0).sourceDate());
    }
}

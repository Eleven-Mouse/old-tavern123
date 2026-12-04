package co.yixiang.yshop.module.order.service.accounting;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.order.controller.admin.reporting.SalesAnalysisQueryVO;
import co.yixiang.yshop.module.order.dal.mysql.accounting.DineReportingMapper;
import co.yixiang.yshop.module.product.api.accounting.ProductAccountingApi;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import co.yixiang.yshop.module.store.api.storeshop.StoreShopApi;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import co.yixiang.yshop.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SalesAnalysisIntegrationTest {
    private JdbcTemplate sql;
    private SalesAnalysisService service;

    @BeforeEach void setup() throws Exception {
        var ds = new JdbcDataSource(); ds.setURL("jdbc:h2:mem:analysis-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=NUMBER"); sql = new JdbcTemplate(ds);
        sql.execute("CREATE TABLE yshop_store_order(id bigint PRIMARY KEY,order_id varchar(64),shop_id bigint,dine_type int DEFAULT 1,paid int DEFAULT 1,order_state int DEFAULT 70,deleted int DEFAULT 0,refund_status int DEFAULT 0,is_system_del int DEFAULT 0,create_time timestamp,payable_amount decimal(18,2),pay_price decimal(18,2),table_id bigint DEFAULT 5,table_code varchar(30) DEFAULT 'A05',server_id bigint DEFAULT 7,uid bigint DEFAULT 1)");
        sql.execute("CREATE TABLE yshop_store_order_cart_info(id bigint PRIMARY KEY,oid bigint,product_id bigint,title varchar(100),spec varchar(100),number int,price decimal(18,2),batch_id bigint)");
        sql.execute("CREATE TABLE yshop_dine_order_batch(id bigint PRIMARY KEY,order_id bigint,member_id bigint,operator_id bigint DEFAULT 0,payable_amount decimal(18,2))");
        sql.execute("CREATE TABLE yshop_dine_item_snapshot(item_id bigint PRIMARY KEY,product_id bigint,category_id varchar(50),unit_name varchar(20),unit_cost decimal(18,2),spec varchar(100),deleted int DEFAULT 0)");
        sql.execute("CREATE TABLE yshop_store_order_status(oid bigint,operator_id bigint,change_type varchar(50),change_time timestamp)");
        sql.update("INSERT INTO yshop_store_order(id,order_id,shop_id,create_time,payable_amount) VALUES(1,'ONE',42,'2026-10-31 20:00:00',80),(2,'TWO',42,'2026-11-01 05:59:59',10),(3,'NEXT',42,'2026-11-01 06:00:00',20),(4,'UNPAID',42,'2026-10-31 20:00:00',100),(5,'CANCELLED',42,'2026-10-31 20:00:00',100),(6,'REFUND',42,'2026-10-31 20:00:00',100),(7,'OTHER',99,'2026-10-31 20:00:00',100)");
        sql.update("UPDATE yshop_store_order SET paid=0 WHERE id=4"); sql.update("UPDATE yshop_store_order SET order_state=80 WHERE id=5"); sql.update("UPDATE yshop_store_order SET refund_status=1 WHERE id=6");
        sql.update("INSERT INTO yshop_store_order_cart_info VALUES(1,1,101,'测试杯装','标准',1,60,11),(2,1,102,'测试瓶装','标准',1,40,11),(3,2,101,'测试杯装','标准',1,10,NULL)");
        for (long id = 3; id <= 7; id++) sql.update("INSERT INTO yshop_store_order_cart_info VALUES(?,?,101,'测试杯装','标准',1,100,NULL)", id + 1, id);
        sql.update("INSERT INTO yshop_dine_order_batch VALUES(11,1,3,7,80)");
        sql.update("INSERT INTO yshop_dine_item_snapshot VALUES(1,101,'10','杯',12,'标准',0),(2,102,'20','瓶',4,'标准',0),(3,101,'10','杯',12,'标准',0)");
        sql.update("INSERT INTO yshop_store_order_status VALUES(1,7,'BIND_MEMBER','2026-10-31 20:00:00')");
        var config = new MybatisConfiguration(); config.setMapUnderscoreToCamelCase(true);
        var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(ds); factory.setConfiguration(config); var sf = factory.getObject(); config.addMapper(DineReportingMapper.class);
        var products = mock(ProductAccountingApi.class); when(products.listOnSale(42L)).thenReturn(List.of(new ProductAccountingApi.Product(103L, "在售零销量", "10")));
        var users = mock(AdminUserApi.class); var employee = new AdminUserRespDTO(); employee.setId(7L); employee.setNickname("小陈"); when(users.getUserList(anyCollection())).thenReturn(List.of(employee));
        var sales = new DineSalesReportService(new SqlSessionTemplate(sf).getMapper(DineReportingMapper.class), shop -> new BusinessDayRule("06:00"), products, new StaffShopScope(mock(StoreShopApi.class)));
        service = new SalesAnalysisService(sales, shop -> new BusinessDayRule("06:00"), users, new StaffShopScope(mock(StoreShopApi.class)));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(7L).setUserType(2).setShopId(42L), null, List.of()));
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void actualSqlRespectsBoundaryStatusesAllocationAndMixedUnits() {
        var query = query(); var result = service.report(query);
        assertEquals(2, result.summary().orderCount()); assertEquals(3, result.summary().quantity());
        assertEquals(0, new BigDecimal("90").compareTo(result.summary().salesAmount()));
        assertEquals(Map.of("杯", 2, "瓶", 1), result.units()); assertEquals(Map.of("杯", 2), result.productUnits().get("101"));
        assertEquals("2026-10", result.months().get(0).name()); assertEquals(1, result.months().size());
        query.setProductId(101L); result = service.report(query);
        assertEquals(0, new BigDecimal("58").compareTo(result.summary().salesAmount()));
        query.setView("server"); result = service.report(query);
        var group = (DineSalesReportService.Group) result.rows().get(0);
        assertEquals("小陈", group.name()); assertEquals(1, group.bindingEventCount());
    }

    @Test void missingCostStaysUnknownAndExportIgnoresDetailPagination() {
        sql.update("DELETE FROM yshop_dine_item_snapshot WHERE item_id=1");
        var query = query(); query.setView("detail"); query.setPageSize(1);
        var result = service.report(query); assertEquals(3, result.total()); assertEquals(1, result.rows().size());
        assertNull(result.summary().grossProfit()); assertEquals(1, result.summary().missingCostLines());
        assertEquals(3, service.export(query).rows().size());
        query.setCategoryId("10"); result = service.report(query);
        assertEquals(1, result.excludedUnknownCategoryLines()); assertEquals(1, result.summary().quantity());
    }

    private SalesAnalysisQueryVO query() {
        var query = new SalesAnalysisQueryVO(); query.setShopId(42L); query.setPreset("custom"); query.setStartDate(LocalDate.of(2026, 10, 31)); query.setEndDate(query.getStartDate()); return query;
    }
}

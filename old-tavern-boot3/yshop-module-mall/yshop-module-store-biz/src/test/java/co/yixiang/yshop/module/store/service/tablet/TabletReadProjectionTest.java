package co.yixiang.yshop.module.store.service.tablet;

import co.yixiang.yshop.module.store.dal.mysql.tablet.TabletReadMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;

class TabletReadProjectionTest {
    private JdbcTemplate sql;
    private TabletReadMapper read;
    @BeforeEach void setup() throws Exception {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:tablet-" + java.util.UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=NUMBER");
        sql = new JdbcTemplate(db);
        var config = new MybatisConfiguration(); config.setMapUnderscoreToCamelCase(true);
        var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(db); factory.setConfiguration(config);
        var session = factory.getObject(); config.addMapper(TabletReadMapper.class);
        read = new SqlSessionTemplate(session).getMapper(TabletReadMapper.class);
        sql.execute("CREATE TABLE yshop_table(id bigint,shop_id bigint,table_code varchar(20),area_name varchar(20),status int,sort int,deleted int)");
        sql.execute("CREATE TABLE yshop_store_order(id bigint,shop_id bigint,table_id bigint,dine_type int,order_state int,state_version int,mark varchar(100),create_time timestamp,deleted int)");
        sql.execute("CREATE TABLE yshop_store_order_cart_info(id bigint,oid bigint,product_id bigint,title varchar(100),spec varchar(50),number int,image varchar(100),cart_info varchar(100))");
        sql.execute("CREATE TABLE yshop_store_product(id bigint,shop_id bigint,ingredients varchar(100),ingredient_pics varchar(100),make_pics varchar(100),deleted int)");
        sql.execute("CREATE TABLE yshop_dine_production(id bigint,item_id bigint,product_id bigint,spec varchar(50),making int,ready int,deleted int)");
        sql.execute("CREATE TABLE yshop_product_preparation(product_id bigint,steps varchar(100),deleted int)");
        sql.execute("CREATE TABLE yshop_voucher_check(id bigint,platform varchar(20),status int,verify_status int,deleted int)");
        sql.execute("CREATE TABLE yshop_voucher_redeem_log(id bigint,voucher_check_id bigint,order_id bigint,amount decimal(10,2),action int,deleted int)");
        sql.update("INSERT INTO yshop_table VALUES(1,2,'A01','大厅',3,1,0),(2,2,'A02','大厅',0,2,0),(3,9,'B01','其他店',0,1,0)");
        sql.update("INSERT INTO yshop_store_order VALUES(10,2,1,1,30,1,'少冰',CURRENT_TIMESTAMP,0)");
        sql.update("INSERT INTO yshop_store_order_cart_info VALUES(100,10,8,'莫吉托','标准',3,'/drink.png','少冰'),(101,10,8,'已退','标准',0,'/drink.png','')");
        sql.update("INSERT INTO yshop_store_product VALUES(8,2,'薄荷','/mint.png','/step.png',0)");
        sql.update("INSERT INTO yshop_dine_production VALUES(1,100,8,'标准',1,1,0)");
        sql.update("INSERT INTO yshop_product_preparation VALUES(8,'加入薄荷',0)");
        sql.execute("ALTER TABLE yshop_store_order ADD uid bigint");
        sql.execute("ALTER TABLE yshop_store_order ADD dine_model int");
        sql.execute("ALTER TABLE yshop_store_order_cart_info ADD batch_id bigint");
        sql.execute("CREATE TABLE yshop_dine_order_batch(id bigint, order_id bigint, member_id bigint, state int)");
        sql.execute("CREATE TABLE yshop_member_tag(id bigint, member_id bigint, tag varchar(50), customer_visible int)");
    }

    @Test void overview_shouldIncludeEmptyTablesAndExcludeOtherShops() {
        var tables = read.tables(2L);
        assertEquals(2, tables.size()); assertEquals(0, tables.get(1).getStatus());
    }
    @Test void items_shouldProjectPartialProgressAndPreparationWithoutRefundedItems() {
        var items = read.items(2L);
        assertEquals(1, items.size());
        assertEquals(1, items.get(0).getMaking()); assertEquals(1, items.get(0).getReady());
        assertEquals("加入薄荷", items.get(0).getProcessSteps());
        assertTrue(read.items(9L).isEmpty());
    }
    @Test void legacyBulkReady_shouldRemainCompatibleWithIncompleteProductionRows() {
        sql.update("UPDATE yshop_store_order SET order_state=40");
        assertEquals(3, read.items(2L).get(0).getReady()); assertEquals(0, read.items(2L).get(0).getMaking());
    }
    @Test void serviceTags_shouldFollowBatchMemberAndHideInternalTags() {
        sql.update("UPDATE yshop_store_order SET uid=1 WHERE id=10");
        sql.update("UPDATE yshop_store_order_cart_info SET batch_id=11 WHERE id=100");
        sql.update("INSERT INTO yshop_dine_order_batch VALUES(11,10,2,20)");
        sql.update("INSERT INTO yshop_member_tag VALUES(1,1,'其他会员',1),(2,2,'少糖',1),(3,2,'内部标签',0)");
        assertEquals("少糖", read.items(2L).get(0).getServiceTags());
    }
    @Test void batchStateReflectsConfirmationWithoutInventingDeletedColumn() {
        sql.update("UPDATE yshop_store_order SET dine_model=2 WHERE id=10");
        sql.update("UPDATE yshop_store_order_cart_info SET batch_id=11 WHERE id=100");
        sql.update("INSERT INTO yshop_dine_order_batch VALUES(11,10,2,10)");
        assertEquals(10, read.items(2L).get(0).getBatchState());
        sql.update("UPDATE yshop_dine_order_batch SET state=20 WHERE id=11");
        assertEquals(20, read.items(2L).get(0).getBatchState());
    }
    @Test void voucher_shouldFindPendingLogWithoutMasterOrderBindingAndShowLatestCancellation() {
        sql.update("INSERT INTO yshop_voucher_check VALUES(5,'douyin',5,0,0)");
        sql.update("INSERT INTO yshop_voucher_redeem_log VALUES(1,5,10,20,5,0)");
        assertEquals(5, read.vouchers(2L).get(0).getAction());
        sql.update("INSERT INTO yshop_voucher_redeem_log VALUES(2,5,10,20,3,0)");
        var vouchers = read.vouchers(2L);
        assertEquals(1, vouchers.size()); assertEquals(3, vouchers.get(0).getAction());
    }
    @Test void timeoutBoundary_shouldOnlyApplyBeforeProductionReady() {
        var now = LocalDateTime.of(2026,10,20,12,0);
        assertTrue(TabletSnapshotService.isTimeout(30, now.minusMinutes(15), now, 15));
        assertFalse(TabletSnapshotService.isTimeout(20, now.minusMinutes(14), now, 15));
        assertFalse(TabletSnapshotService.isTimeout(40, now.minusMinutes(30), now, 15));
    }
}

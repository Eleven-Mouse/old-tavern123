package co.yixiang.yshop.module.order.service.accounting;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.order.controller.admin.reporting.*;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.*;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineProductionDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.accounting.*;
import co.yixiang.yshop.module.order.dal.mysql.production.DineProductionMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.product.api.accounting.*;
import co.yixiang.yshop.module.product.dal.mysql.accounting.ProductAccountingMapper;
import co.yixiang.yshop.module.store.api.setting.*;
import co.yixiang.yshop.module.store.api.storeshop.StoreShopApi;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DineAccountingReportTest {
    private JdbcTemplate sql;
    private DineItemSnapshotService snapshots;
    private DineProductionEventService output;
    private DineSalesReportService sales;
    private DinePayrollReportService payroll;
    private StoreOrderCartInfoMapper items;
    private StoreBusinessDayApi days;
    private DineReportingMapper reports;
    private StoreShopApi shops;
    private org.springframework.jdbc.datasource.DataSourceTransactionManager transactions;

    @BeforeEach void setup() throws Exception {
        var ds=new JdbcDataSource();ds.setURL("jdbc:h2:mem:accounting-"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=NUMBER");sql=new JdbcTemplate(ds);
        transactions=new org.springframework.jdbc.datasource.DataSourceTransactionManager(ds);
        var config=new MybatisConfiguration();var factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(config);
        var sf=factory.getObject();
        for(var type:List.of(DineItemSnapshotMapper.class,DineProductionEventMapper.class,DineReportingMapper.class,StoreOrderCartInfoMapper.class,DineProductionMapper.class,ProductAccountingMapper.class))config.addMapper(type);
        for(var type:List.of(DineItemSnapshotDO.class,DineProductionEventDO.class,StoreOrderCartInfoDO.class,DineProductionDO.class))createTable(type);
        sql.execute("CREATE UNIQUE INDEX output_idempotency ON yshop_dine_production_event(order_id,item_id,request_key)");
        sql.execute("CREATE TABLE IF NOT EXISTS yshop_dine_order_batch(id bigint PRIMARY KEY,order_id bigint,member_id bigint,operator_id bigint,payable_amount decimal(18,2),attribution_id bigint,attribution_employee_id bigint,business_date date)");
        sql.execute("CREATE TABLE yshop_store_order(id bigint PRIMARY KEY,dine_model int,order_id varchar(64),shop_id bigint,dine_type int DEFAULT 1,paid int DEFAULT 1,order_state int DEFAULT 70,deleted int DEFAULT 0,refund_status int DEFAULT 0,is_system_del int DEFAULT 0,create_time timestamp,payable_amount decimal(18,2),pay_price decimal(18,2),table_id bigint,table_code varchar(30),server_id bigint,uid bigint)");
        sql.execute("CREATE TABLE yshop_store_order_status(id bigint AUTO_INCREMENT PRIMARY KEY,oid bigint,operator_id bigint,change_type varchar(50),change_time timestamp)");
        sql.execute("CREATE TABLE yshop_store_product(id bigint PRIMARY KEY,shop_id bigint,store_name varchar(100),cate_id varchar(255),unit_name varchar(64),is_show int DEFAULT 1,deleted int DEFAULT 0)");
        sql.execute("CREATE TABLE yshop_store_product_attr_value(id bigint PRIMARY KEY,product_id bigint,sku varchar(100),cost decimal(18,4))");
        sql.update("INSERT INTO yshop_store_product(id,shop_id,store_name,cate_id,unit_name) VALUES(101,1,'测试酒','10','杯'),(102,1,'花生','20','份'),(103,1,'零销量酒','10','杯')");
        sql.update("INSERT INTO yshop_store_product_attr_value VALUES(1,101,'标准',12),(2,102,'标准',4),(3,103,'标准',9)");
        var session=new SqlSessionTemplate(sf);items=session.getMapper(StoreOrderCartInfoMapper.class);
        var product=new ProductAccountingApiImpl(session.getMapper(ProductAccountingMapper.class));
        days=shop->new BusinessDayRule(shop==2?"04:00":"06:00");
        snapshots=new DineItemSnapshotService(session.getMapper(DineItemSnapshotMapper.class),items,product);
        output=new DineProductionEventService(session.getMapper(DineProductionEventMapper.class),session.getMapper(DineItemSnapshotMapper.class),items,session.getMapper(DineProductionMapper.class),days);
        reports=session.getMapper(DineReportingMapper.class);
        shops=mock(StoreShopApi.class);when(shops.requireSingleShopId()).thenReturn(1L);
        var staffScope=new StaffShopScope(shops);
        sales=new DineSalesReportService(reports,days,product,staffScope);payroll=new DinePayrollReportService(reports,days,staffScope);
        login(1L);
        order(11,1,"2026-10-21 20:00:00","80","100");item(1,11,101,1,"60");item(2,11,102,1,"40");snapshots.captureOrder(11L);
    }
    @AfterEach void clear(){SecurityContextHolder.clearContext();}

    @Test void mixedCategoryAllocatesReceiptBeforeFilteringAndPreservesMissingVsZero(){
        var q=query("2026-10-21","2026-10-21");var all=sales.report(q);
        assertMoney("80.00",all.summary().salesAmount());assertMoney("16.0000",all.summary().costAmount());assertMoney("64.0000",all.summary().grossProfit());assertEquals(1,all.summary().cupCount());
        q.setProductId(101L);var selected=sales.report(q);assertMoney("48.00",selected.summary().salesAmount());assertMoney("36.0000",selected.summary().grossProfit());
        assertMoney("48.00",selected.tables().get(0).summary().salesAmount());assertMoney("48.00",selected.servers().get(0).summary().salesAmount());
        q.setProductId(null);q.setCategoryId("20");assertMoney("32.00",sales.report(q).summary().salesAmount());
    }
    @Test void costAndCategorySnapshotsDoNotFollowLaterProductEdits(){
        sql.update("UPDATE yshop_store_product_attr_value SET cost=99 WHERE product_id=101");sql.update("UPDATE yshop_store_product SET cate_id='99',unit_name='瓶' WHERE id=101");
        snapshots.captureOrder(11L);var q=query("2026-10-21","2026-10-21");q.setCategoryId("10");var result=sales.report(q);
        assertMoney("12.0000",result.lines().get(0).getUnitCost());assertEquals(1,result.summary().cupCount());assertMoney("48.00",result.summary().salesAmount());
    }
    @Test void legacyMissingCostIsUnknownAndConfirmedZeroCostRemainsZero(){
        sql.update("DELETE FROM yshop_dine_item_snapshot WHERE item_id=1");var q=query("2026-10-21","2026-10-21");q.setProductId(101L);var result=sales.report(q);
        assertNull(result.summary().grossProfit());assertNull(result.summary().costAmount());assertEquals(1,result.summary().missingCostLines());assertEquals(1,result.summary().unknownUnitQuantity());assertMoney("48.00",result.summary().salesAmount());
        sql.update("UPDATE yshop_store_product_attr_value SET cost=0 WHERE product_id=101");snapshots.capture(items.selectById(1L));assertMoney("48.0000",sales.report(q).summary().grossProfit());
    }
    @Test void exchangeCanClearKnownCostAndSplitCopiesWithoutInventingMissingHistory(){
        sql.update("UPDATE yshop_store_product_attr_value SET cost=NULL WHERE product_id=101");snapshots.exchange(items.selectById(1L));
        assertNull(sql.queryForObject("SELECT unit_cost FROM yshop_dine_item_snapshot WHERE item_id=1",BigDecimal.class));
        item(3,11,102,1,"40");snapshots.copy(2L,3L);assertMoney("4.0000",sql.queryForObject("SELECT unit_cost FROM yshop_dine_item_snapshot WHERE item_id=3",BigDecimal.class));
        item(4,11,101,1,"60");snapshots.copy(999L,4L);assertEquals(0,sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_item_snapshot WHERE item_id=4",Integer.class));
    }
    @Test void giftHasZeroRevenueButRealCost(){
        item(3,11,101,1,"0");snapshots.capture(items.selectById(3L));var gift=sales.report(query("2026-10-21","2026-10-21")).lines().stream().filter(r->r.getItemId()==3).findFirst().orElseThrow();
        assertMoney("0.00",gift.getSalesAmount());assertMoney("-12.0000",gift.getGrossProfit());
    }
    @Test void businessDateIncludesNextMorningAndExcludesExactNextBoundary(){
        order(12,1,"2026-10-22 05:59:59","10","10");item(3,12,101,1,"10");order(13,1,"2026-10-22 06:00:00","20","20");item(4,13,101,1,"20");
        assertEquals(2,sales.report(query("2026-10-21","2026-10-21")).summary().orderCount());
        var q=query("2026-10-22","2026-10-22");assertMoney("20.00",sales.report(q).summary().salesAmount());
    }
    @Test void shopScopeFiltersBothFactsAndCatalog(){
        order(12,2,"2026-10-21 20:00:00","900","900");item(3,12,101,1,"900");order(13,2,"2026-10-21 20:00:00","700","700");item(4,13,101,1,"700");
        assertMoney("80.00",sales.report(query("2026-10-21","2026-10-21")).summary().salesAmount());
        var q=query("2026-10-21","2026-10-21");q.setShopId(2L);assertThrows(ServiceException.class,()->sales.report(q));
        login(null);assertMoney("80.00",sales.report(query("2026-10-21","2026-10-21")).summary().salesAmount());q.setShopId(1L);assertMoney("80.00",sales.report(q).summary().salesAmount());
    }
    @Test void refundCancelledAndUnpaidOrdersDoNotBecomeSales(){
        for(int n=12;n<=14;n++){order(n,1,"2026-10-21 20:00:00","10","10");item(n,n,101,1,"10");}
        sql.update("UPDATE yshop_store_order SET paid=0 WHERE id=12");sql.update("UPDATE yshop_store_order SET order_state=-10 WHERE id=13");sql.update("UPDATE yshop_store_order SET refund_status=2 WHERE id=14");
        assertEquals(1,sales.report(query("2026-10-21","2026-10-21")).summary().orderCount());
    }
    @Test void zeroSalesProductsAndRealBindingEventsAreKeptDistinctFromCustomers(){
        sql.update("INSERT INTO yshop_store_order_status(oid,operator_id,change_type,change_time) VALUES(11,3,'BIND_MEMBER','2026-10-21 20:10:00'),(11,3,'OTHER','2026-10-21 20:11:00'),(11,3,'BIND_MEMBER','2026-10-20 20:10:00')");
        var result=sales.report(query("2026-10-21","2026-10-21"));assertEquals(0,result.products().stream().filter(g->g.id()==103).findFirst().orElseThrow().summary().quantity());
        assertEquals(1,result.servers().get(0).bindingEventCount());assertEquals(1,result.servers().get(0).customerCount());assertEquals(20,result.tables().get(0).peakHour());
    }
    @Test void splitOutputRecordsTwoMakersAndRetryDoesNotDuplicate(){
        sql.update("UPDATE yshop_store_order_cart_info SET number=10 WHERE id=1");
        var order=StoreOrderDO.builder().id(11L).shopId(1L).build();var item=items.selectById(1L);
        output.recordReady(order,item,3L,3,"ready-3");output.recordReady(order,item,8L,7,"ready-7");output.recordReady(order,item,8L,7,"ready-7");
        assertEquals(2,sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_production_event",Integer.class));assertEquals(3,sql.queryForObject("SELECT SUM(quantity) FROM yshop_dine_production_event WHERE maker_id=3",Integer.class));
        assertEquals(7,sql.queryForObject("SELECT SUM(quantity) FROM yshop_dine_production_event WHERE maker_id=8",Integer.class));
        assertThrows(IllegalStateException.class,()->output.recordReady(order,item,3L,7,"ready-7"));
        sql.update("UPDATE yshop_store_order SET order_state=-10 WHERE id=11");sql.update("UPDATE yshop_store_order_cart_info SET number=0 WHERE id=1");
        var today=days.getRule(1L).dateOf(LocalDateTime.now());var result=payroll.report(query(today.toString(),today.toString()));assertEquals(10,result.daily().stream().mapToInt(PayrollRow::getCupCount).sum());
    }
    @Test void bulkCompletionOnlyRecordsRemainingAndAutoCompletionDoesNotDoubleCount(){
        sql.update("UPDATE yshop_store_order_cart_info SET number=10 WHERE id=1");sql.update("UPDATE yshop_store_order_cart_info SET number=0 WHERE id=2");
        sql.update("INSERT INTO yshop_dine_production(order_id,item_id,product_id,spec,making,ready) VALUES(11,1,101,'标准',7,3)");
        var order=StoreOrderDO.builder().id(11L).shopId(1L).build();output.recordReady(order,items.selectById(1L),3L,3,"first");output.recordBulkReady(order,8L,"finish");
        assertEquals(10,sql.queryForObject("SELECT SUM(quantity) FROM yshop_dine_production_event",Integer.class));sql.update("UPDATE yshop_dine_production SET ready=10,making=0 WHERE item_id=1");output.recordBulkReady(order,8L,"auto");
        assertEquals(2,sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_production_event",Integer.class));
    }
    @Test void storedBusinessDatesSurviveLaterRuleChangeAndMonthlyCapResets(){
        for(int day=1;day<=26;day++)event(day,3,50,"杯",LocalDate.of(2026,10,day));event(100,3,50,"杯",LocalDate.of(2026,11,1));
        payroll=new DinePayrollReportService(reports,shop->new BusinessDayRule("00:00"),new StaffShopScope(mock(StoreShopApi.class)));
        var result=payroll.report(query("2026-10-01","2026-11-01"));assertMoney("5000",result.monthly().get(0).getTotalAmount());assertMoney("500",result.monthly().get(1).getTotalAmount());
        assertEquals(LocalDate.of(2026,10,1),result.daily().get(0).getStatDate());
        var tail=payroll.report(query("2026-10-25","2026-10-26"));assertEquals(0,tail.daily().get(0).getTotalAmount().signum());
    }

    @Test void categoryMissingAndDifferentBindingOperatorAreExplicit(){
        sql.update("DELETE FROM yshop_dine_item_snapshot WHERE item_id=1");var q=query("2026-10-21","2026-10-21");q.setCategoryId("10");
        var result=sales.report(q);assertEquals(1,result.excludedUnknownCategoryLines());assertEquals(0,result.summary().quantity());
        sql.update("INSERT INTO yshop_store_order_status(oid,operator_id,change_type,change_time) VALUES(11,8,'BIND_MEMBER','2026-10-21 20:10:00')");
        q.setCategoryId(null);q.setServerId(8L);result=sales.report(q);assertEquals(0,result.summary().orderCount());assertEquals(1,result.servers().get(0).bindingEventCount());assertEquals(8L,result.servers().get(0).id());
    }

    @Test void apiDatesStayStringsAndRawMemberIdsAreNotExposed() throws Exception {
        var result=sales.report(query("2026-10-21","2026-10-21"));
        var json=new com.fasterxml.jackson.databind.ObjectMapper().registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule()).enable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).writeValueAsString(result);
        var tree=new com.fasterxml.jackson.databind.ObjectMapper().readTree(json);assertEquals("2026-10-21",tree.get("startDate").asText());assertFalse(tree.get("lines").get(0).has("memberId"));
    }
    @Test void unknownUnitsAndLegacyFinalMakerRemainReviewItems(){
        event(1,3,2,null,LocalDate.of(2026,10,21));event(2,3,4,"瓶",LocalDate.of(2026,10,21));event(3,8,3,"杯",LocalDate.of(2026,10,21));
        sql.update("UPDATE yshop_store_order_cart_info SET maker_id=3,made_time='2026-10-21 23:00:00',number=10 WHERE id=1");
        var result=payroll.report(query("2026-10-21","2026-10-21"));assertEquals(2,result.unknownUnitQuantity());assertEquals(3,result.daily().get(0).getCupCount());assertTrue(result.legacyQuantity()>0);
    }
    @Test void salaryTiersUseHighestTierAndPartialCap(){
        for(int count:new int[]{14,15,29,30,49,50,100}){var row=DinePayrollReportService.calculate(LocalDate.of(2026,10,21),3L,count,BigDecimal.ZERO);assertMoney(count<15?"200":count<30?"300":count<50?"400":"500",row.getTotalAmount());}
        var row=DinePayrollReportService.calculate(LocalDate.of(2026,10,21),3L,50,new BigDecimal("4900"));assertMoney("100",row.getBaseAmount());assertEquals(0,row.getTierAmount().signum());
    }

    @Test void sameMakerHasSeparateStoreCapAndYearBoundaryKeepsStoredDates(){
        event(1,3,50,"杯",LocalDate.of(2025,12,31));event(2,3,50,"杯",LocalDate.of(2026,1,1));event(3,3,50,"杯",LocalDate.of(2026,1,1));
        sql.update("UPDATE yshop_dine_production_event SET shop_id=2 WHERE id=3");
        var result=payroll.report(query("2025-12-31","2026-01-01"));assertEquals(2,result.monthly().size());assertMoney("500",result.monthly().get(0).getTotalAmount());assertMoney("500",result.monthly().get(1).getTotalAmount());
        login(2L);var other=payroll.report(query("2026-01-01","2026-01-01"));assertMoney("500",other.monthly().get(0).getTotalAmount());
    }

    @Test void initialDetailAndSnapshotInsertAreOneTransaction(){
        var target=new co.yixiang.yshop.module.order.service.storeordercartinfo.StoreOrderCartInfoServiceImpl();
        var products=org.mockito.Mockito.mock(co.yixiang.yshop.module.product.service.storeproduct.AppStoreProductService.class);
        var skus=org.mockito.Mockito.mock(co.yixiang.yshop.module.product.service.storeproductattrvalue.StoreProductAttrValueService.class);
        var product=co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO.builder().id(101L).storeName("测试酒").build();
        org.mockito.Mockito.when(products.getById(org.mockito.ArgumentMatchers.anyString())).thenReturn(product);
        org.mockito.Mockito.when(skus.getOne(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(co.yixiang.yshop.module.product.dal.dataobject.storeproductattrvalue.StoreProductAttrValueDO.builder().price(BigDecimal.TEN).build());
        org.springframework.test.util.ReflectionTestUtils.setField(target,"appStoreProductService",products);org.springframework.test.util.ReflectionTestUtils.setField(target,"storeProductAttrValueService",skus);
        org.springframework.test.util.ReflectionTestUtils.setField(target,"attribution",org.mockito.Mockito.mock(co.yixiang.yshop.module.order.service.attribution.CustomerAttributionService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(target,"accounting",snapshots);org.springframework.test.util.ReflectionTestUtils.setField(target,"baseMapper",items);
        var proxy=new org.springframework.aop.framework.ProxyFactory(target);proxy.setProxyTargetClass(true);
        proxy.addAdvice(new org.springframework.transaction.interceptor.TransactionInterceptor(transactions,new org.springframework.transaction.annotation.AnnotationTransactionAttributeSource()));
        var service=(co.yixiang.yshop.module.order.service.storeordercartinfo.StoreOrderCartInfoServiceImpl)proxy.getProxy();
        sql.execute("ALTER TABLE yshop_dine_item_snapshot ADD CONSTRAINT reject_new_snapshot CHECK(item_id<=2)");
        assertThrows(RuntimeException.class,()->service.saveCartInfoSync(11L,"order",List.of("101"),List.of("1"),List.of("标准"),List.of()));
        assertEquals(2,sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order_cart_info",Integer.class));
        sql.execute("ALTER TABLE yshop_dine_item_snapshot DROP CONSTRAINT reject_new_snapshot");
        service.saveCartInfoSync(11L,"order",List.of("101"),List.of("1"),List.of("标准"),List.of());
        assertEquals(3,sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order_cart_info",Integer.class));assertEquals(3,sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_item_snapshot",Integer.class));
        var attribution=(co.yixiang.yshop.module.order.service.attribution.CustomerAttributionService)org.springframework.test.util.ReflectionTestUtils.getField(target,"attribution");
        org.mockito.Mockito.doThrow(new RuntimeException("归属快照写入失败")).when(attribution).captureOrder(11L);
        assertThrows(RuntimeException.class,()->service.saveCartInfoSync(11L,"order",List.of("101"),List.of("1"),List.of("标准"),List.of()));
        assertEquals(3,sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order_cart_info",Integer.class));assertEquals(3,sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_item_snapshot",Integer.class));
    }

    private void createTable(Class<?> type){
        var info=TableInfoHelper.getTableInfo(type);var columns=new StringBuilder(info.getKeyColumn()+" bigint "+(info.getKeyColumn().equals("id")?"GENERATED BY DEFAULT AS IDENTITY ":"")+"PRIMARY KEY");
        for(var field:info.getFieldList()){
            var value=field.getPropertyType();String ddl=value==BigDecimal.class?"decimal(18,4)":value==LocalDateTime.class?"timestamp":value==LocalDate.class?"date":value==Long.class?"bigint":value==Integer.class||value==Boolean.class?"int":"varchar(4096)";
            columns.append(", ").append(field.getColumn()).append(" ").append(ddl);if(field.getProperty().equals("deleted"))columns.append(" DEFAULT 0");
        }
        sql.execute("CREATE TABLE "+info.getTableName()+"("+columns+")");
    }
    private void order(long id,long shop,String time,String settled,String price){sql.update("INSERT INTO yshop_store_order(id,order_id,shop_id,create_time,payable_amount,pay_price,table_id,table_code,server_id,uid) VALUES(?,?,?,?,?,?,5,'A01',3,7)",id,"0001234567890123456789"+id,shop,LocalDateTime.parse(time.replace(' ','T')),settled,price);}
    private void item(long id,long order,long product,int count,String price){sql.update("INSERT INTO yshop_store_order_cart_info(id,oid,order_id,product_id,title,spec,number,price) VALUES(?,?,?,?,'测试商品','标准',?,?)",id,order,"business-"+order,product,count,price);}
    private void event(long id,long maker,int quantity,String unit,LocalDate date){sql.update("INSERT INTO yshop_dine_production_event(id,shop_id,order_id,item_id,product_id,maker_id,quantity,unit_name,completed_time,business_date,day_start,request_key) VALUES(?,1,11,?,?,?,?,?,?,?,'06:00',?)",id,id,101,maker,quantity,unit,date.plusDays(1).atTime(1,0),date,"event-"+id);}
    private ReportQueryVO query(String start,String end){var q=new ReportQueryVO();q.setStartDate(LocalDate.parse(start));q.setEndDate(LocalDate.parse(end));return q;}
    private void login(Long shop){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(3L).setUserType(2).setShopId(shop),"",List.of()));}
    private void assertMoney(String expected,BigDecimal actual){assertNotNull(actual);assertEquals(0,new BigDecimal(expected).compareTo(actual));}
}

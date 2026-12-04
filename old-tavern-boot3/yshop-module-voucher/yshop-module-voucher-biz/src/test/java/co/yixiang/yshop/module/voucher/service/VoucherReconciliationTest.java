package co.yixiang.yshop.module.voucher.service;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.excel.core.util.ExcelUtils;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.voucher.controller.vo.*;
import co.yixiang.yshop.module.voucher.dal.mysql.VoucherReconciliationMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import org.apache.poi.ss.usermodel.*;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VoucherReconciliationTest {
    private JdbcTemplate sql;
    private VoucherReconciliationService service;

    @BeforeEach void setup() throws Exception {
        new cn.hutool.extra.spring.SpringUtil().postProcessBeanFactory(new org.springframework.beans.factory.support.DefaultListableBeanFactory());
        var database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:reconciliation-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        sql = new JdbcTemplate(database);
        sql.execute("CREATE TABLE yshop_store_order(id bigint PRIMARY KEY,order_id varchar(64),shop_id bigint,table_code varchar(50),deleted int DEFAULT 0)");
        sql.execute("CREATE TABLE yshop_table_business_session(id bigint PRIMARY KEY,shop_id bigint,table_code varchar(50))");
        sql.execute("CREATE TABLE yshop_voucher_check(id bigint PRIMARY KEY,voucher_code varchar(64),platform varchar(20),product_name varchar(100),voucher_amount decimal(10,2),verify_status int,table_code varchar(50),checker_id bigint,deleted int DEFAULT 0)");
        sql.execute("CREATE TABLE yshop_voucher_redeem_log(id bigint PRIMARY KEY,voucher_check_id bigint,order_id bigint,table_session_id bigint,action int,amount decimal(10,2),before_status int,after_status int,operator_id bigint,reason varchar(200),platform_request_id varchar(64),create_time timestamp,deleted int DEFAULT 0)");
        sql.update("INSERT INTO yshop_store_order VALUES(11,'000123456789012345678901',1,'CURRENT',0),(22,'OTHER-SHOP',2,'B01',0)");
        sql.update("INSERT INTO yshop_table_business_session VALUES(101,1,'A01'),(202,2,'SECRET')");
        sql.update("INSERT INTO yshop_voucher_check VALUES(1,'001234567890123456789','douyin','测试券',100,1,'MASTER',999,0),(2,'MT-TEST','meituan','美团券',50,0,'M01',999,0)");
        var configuration = new MybatisConfiguration();
        var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(database); factory.setConfiguration(configuration);
        var sessionFactory = factory.getObject(); configuration.addMapper(VoucherReconciliationMapper.class);
        service = new VoucherReconciliationService(new SqlSessionTemplate(sessionFactory).getMapper(VoucherReconciliationMapper.class));
        login(1L, 2);
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void filtersAndSummaryUseLogOperatorAndInclusiveTimeBoundaries() {
        log(1,1,11,101L,5,3,"2026-10-01 00:00:00");
        log(2,1,11,101L,5,3,"2026-10-31 23:59:59");
        log(3,1,11,101L,5,3,"2026-11-01 00:00:00");
        log(4,2,11,101L,5,3,"2026-10-10 12:00:00");
        log(5,1,11,101L,2,3,"2026-10-10 12:00:00");
        log(6,1,11,101L,5,4,"2026-10-10 12:00:00");
        var q = query(); q.setPlatform("douyin"); q.setOperatorId(3L); q.setAction(5); q.setTableCode(" A01 ");
        q.setStartTime(LocalDateTime.parse("2026-10-01T00:00:00")); q.setEndTime(LocalDateTime.parse("2026-10-31T23:59:59"));
        var result = service.page(q);
        assertEquals(2, result.total()); assertEquals(2, result.list().get(0).getId());
        assertEquals(new BigDecimal("40.00"), result.summary().getPendingAmount());
        assertEquals(0, result.summary().getRedeemLogAmount().signum());
        assertEquals(2, service.export(q).size());
        q.setOperatorId(999L); assertEquals(0, service.page(q).total());
    }

    @Test void exportIncludesAllPagesAndKeepsStableOrder() {
        for (int i=1;i<=205;i++) log(i,1,11,101L,5,3,"2026-10-01 00:00:00");
        var q = query(); q.setPageNo(3); q.setPageSize(10);
        var page = service.page(q); var exported = service.export(q);
        assertEquals(205, page.total()); assertEquals(10, page.list().size());
        assertEquals(185, page.list().get(0).getId()); assertEquals(205, exported.size());
        assertEquals(205, exported.get(0).getId()); assertEquals(1, exported.get(204).getId());
        assertEquals(new BigDecimal("4100.00"), page.summary().getPendingAmount());
    }

    @Test void shopScopeAppliesToPageSummaryAndExport() {
        log(1,1,11,101L,5,3,"2026-10-01 00:00:00"); log(2,2,22,202L,5,3,"2026-10-01 00:00:00");
        assertEquals(1, service.page(query()).total()); assertEquals(11, service.export(query()).get(0).getOrderId());
        login(2L,2); assertEquals(22, service.page(query()).list().get(0).getOrderId());
        assertEquals(1, service.export(query()).size());
    }

    @Test void tableSnapshotWinsAndCrossShopSessionCannotLeakTable() {
        log(1,1,11,101L,5,3,"2026-10-01 00:00:00"); log(2,1,11,202L,5,3,"2026-10-01 00:00:00");
        var q=query(); q.setTableCode("A01"); var row=service.page(q).list().get(0);
        assertEquals(1,row.getId()); assertEquals("营业会话",row.getTableSource());
        q.setTableCode("SECRET"); assertEquals(0,service.page(q).total());
        q.setTableCode("CURRENT"); assertEquals("当前订单",service.page(q).list().get(0).getTableSource());
    }

    @Test void missingAndSoftDeletedRelationsRemainHonestAndScoped() {
        log(1,999,11,null,5,3,"2026-10-01 00:00:00"); log(2,1,999,null,5,3,"2026-10-01 00:00:00");
        assertEquals(1,service.page(query()).total());
        assertEquals("券主档缺失",service.page(query()).list().get(0).getAssociationNote());
        login(null,2); assertEquals(2,service.page(query()).total());
        assertTrue(service.page(query()).list().get(0).getAssociationNote().contains("门店归属不可验证"));
        sql.update("UPDATE yshop_store_order SET deleted=1 WHERE id=11");
        log(3,1,11,null,5,3,"2026-10-01 00:00:00"); login(1L,2);
        assertTrue(service.page(query()).list().get(0).getAssociationNote().contains("软删除"));
        sql.update("UPDATE yshop_voucher_redeem_log SET deleted=1 WHERE id=3"); assertEquals(1,service.page(query()).total());
    }

    @Test void currentMasterTableFallbackIsExplicit() {
        sql.update("UPDATE yshop_store_order SET table_code=NULL WHERE id=11");
        log(1,1,11,null,5,3,"2026-10-01 00:00:00");
        var q=query();q.setTableCode("MASTER");
        assertEquals("当前券主档",service.page(q).list().get(0).getTableSource());
    }

    @Test void actionAmountsAreSeparateAndNeverCalledPlatformConfirmation() {
        for(int action=1;action<=5;action++) log(action,1,11,null,action,3,"2026-10-01 00:00:00");
        var result=service.page(query()); var sum=result.summary();
        assertEquals(5,sum.getRecordCount()); assertEquals(1,sum.getPendingCount());
        assertEquals(new BigDecimal("20.00"),sum.getRedeemLogAmount()); assertEquals(new BigDecimal("20.00"),sum.getCancelLogAmount());
        assertTrue(result.list().stream().filter(r->r.getAction()==2).findFirst().orElseThrow().getResultLabel().contains("未留存平台凭证"));
        assertTrue(service.export(query()).stream().allMatch(r->r.getPlatformReceipt().contains("未留存")));
    }

    @Test void emptyResultsHaveZeroSummaryAndEmptyExport() {
        var result=service.page(query()); assertEquals(0,result.total()); assertTrue(result.list().isEmpty());
        assertEquals(0,result.summary().getPendingAmount().signum()); assertTrue(service.export(query()).isEmpty());
    }

    @Test void jsonMasksCodeWhilePrivilegedExportPreservesFullCode() throws Exception {
        log(1,1,11,null,5,3,"2026-10-01 00:00:00");
        var row=service.page(query()).list().get(0); row.setCreateTime(null);
        var json=new ObjectMapper().writeValueAsString(row);
        var tree=new ObjectMapper().readTree(json);
        assertFalse(tree.has("voucherCode")); assertEquals("00****89",tree.get("voucherCodeMasked").asText());
        assertEquals("001234567890123456789",service.export(query()).get(0).getVoucherCode());
    }

    @Test void xlsxHasAllRowsTextIdentifiersAndNoFormulaExecution() throws Exception {
        for(int i=1;i<=25;i++) log(i,1,11,null,5,3,"2026-10-01 00:00:00");
        sql.update("UPDATE yshop_voucher_redeem_log SET reason='=1+1'");
        var response=new MockHttpServletResponse();
        ExcelUtils.write(response,"验券对账.xlsx","对账流水",VoucherReconciliationExcelVO.class,service.export(query()));
        try(var book=WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            var sheet=book.getSheetAt(0); assertEquals(25,sheet.getLastRowNum());
            var head=sheet.getRow(0); var row=sheet.getRow(1);
            for(int c=0;c<head.getLastCellNum();c++) {
                var title=head.getCell(c).getStringCellValue();
                if(title.equals("券码")) assertEquals("001234567890123456789",row.getCell(c).getStringCellValue());
                if(title.equals("业务订单号")) assertEquals("000123456789012345678901",row.getCell(c).getStringCellValue());
                if(title.equals("原因")) { assertEquals(CellType.STRING,row.getCell(c).getCellType()); assertEquals("=1+1",row.getCell(c).getStringCellValue()); }
            }
        }
        assertTrue(response.getHeader("Content-Disposition").contains(".xlsx"));
    }

    @Test void anonymousAndMemberCannotAccessService() {
        SecurityContextHolder.clearContext(); assertThrows(ServiceException.class,()->service.page(query()));
        login(1L,1); assertThrows(ServiceException.class,()->service.export(query()));
    }

    @Test void invalidDatesFiltersAndPaginationAreRejected() {
        try(var factory=Validation.buildDefaultValidatorFactory()) {
            var validator=factory.getValidator();var q=query(); assertTrue(validator.validate(q).isEmpty());
            q.setStartTime(LocalDateTime.parse("2026-11-01T00:00:00"));q.setEndTime(LocalDateTime.parse("2026-10-01T00:00:00"));
            assertFalse(validator.validate(q).isEmpty());
            q=query();q.setPlatform("invalid");q.setOperatorId(0L);q.setAction(6);q.setPageNo(0);
            assertTrue(validator.validate(q).size()>=4);
        }
    }

    private VoucherReconciliationQueryVO query() { return new VoucherReconciliationQueryVO(); }
    private void login(Long shop,int type) {
        var user=new LoginUser().setId(3L).setUserType(type).setShopId(shop);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user,"",java.util.List.of()));
    }
    private void log(long id,long voucher,long order,Long session,int action,long operator,String time) {
        sql.update("INSERT INTO yshop_voucher_redeem_log VALUES(?,?,?,?,?,20,0,5,?,'测试原因',?,?,0)",id,voucher,order,session,action,operator,"local-"+id,LocalDateTime.parse(time.replace(' ','T')));
    }
}

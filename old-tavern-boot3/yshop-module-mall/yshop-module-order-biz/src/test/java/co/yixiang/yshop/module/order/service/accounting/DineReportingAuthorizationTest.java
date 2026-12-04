package co.yixiang.yshop.module.order.service.accounting;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.controller.admin.reporting.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.apache.poi.ss.usermodel.*;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DineReportingAuthorizationTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean SecurityFrameworkService ss(){return mock(SecurityFrameworkService.class);}
        @Bean DineSalesReportService sales(){return mock(DineSalesReportService.class);}
        @Bean DinePayrollReportService payroll(){return mock(DinePayrollReportService.class);}
        @Bean DineReportingController controller(DineSalesReportService sales,DinePayrollReportService payroll){return new DineReportingController(sales,payroll);}
    }
    @BeforeEach void excelContext(){new cn.hutool.extra.spring.SpringUtil().postProcessBeanFactory(new org.springframework.beans.factory.support.DefaultListableBeanFactory());}
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    private void login(){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(3L).setUserType(2).setShopId(1L),"",List.of()));}

    @Test void anonymousIsDeniedEvenIfPermissionServiceAllows(){
        try(var context=new AnnotationConfigApplicationContext(Config.class)){
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test","guest",AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            when(context.getBean(SecurityFrameworkService.class).hasPermission(anyString())).thenReturn(true);var controller=context.getBean(DineReportingController.class);var q=new ReportQueryVO();
            assertThrows(AccessDeniedException.class,()->controller.sales(q));assertThrows(AccessDeniedException.class,()->controller.salary(q));
            assertThrows(AccessDeniedException.class,()->controller.exportSales(q,"detail",new MockHttpServletResponse()));assertThrows(AccessDeniedException.class,()->controller.exportSalary(q,"daily",new MockHttpServletResponse()));
            verifyNoInteractions(context.getBean(DineSalesReportService.class),context.getBean(DinePayrollReportService.class));
        }
    }
    @Test void salesQueryDoesNotGrantPayrollOrExport(){
        try(var context=new AnnotationConfigApplicationContext(Config.class)){
            login();when(context.getBean(SecurityFrameworkService.class).hasPermission("order:analysis:query")).thenReturn(true);var controller=context.getBean(DineReportingController.class);var q=new ReportQueryVO();
            controller.sales(q);assertThrows(AccessDeniedException.class,()->controller.salary(q));assertThrows(AccessDeniedException.class,()->controller.exportSales(q,"detail",new MockHttpServletResponse()));
            verify(context.getBean(DineSalesReportService.class)).report(q);verifyNoInteractions(context.getBean(DinePayrollReportService.class));
        }
    }
    @Test void payrollPermissionIsIndependentOfSalesPermission(){
        try(var context=new AnnotationConfigApplicationContext(Config.class)){
            login();when(context.getBean(SecurityFrameworkService.class).hasPermission("salary:report:query")).thenReturn(true);var controller=context.getBean(DineReportingController.class);var q=new ReportQueryVO();
            controller.salary(q);assertThrows(AccessDeniedException.class,()->controller.sales(q));assertThrows(AccessDeniedException.class,()->controller.exportSalary(q,"monthly",new MockHttpServletResponse()));
            verify(context.getBean(DinePayrollReportService.class)).report(q);verifyNoInteractions(context.getBean(DineSalesReportService.class));
        }
    }
    @Test void actualWorkbookPreservesIdentifiersUnknownCostsAndTextFormula() throws Exception {
        try(var context=new AnnotationConfigApplicationContext(Config.class)){
            login();when(context.getBean(SecurityFrameworkService.class).hasPermission("order:analysis:export")).thenReturn(true);
            var lines=new ArrayList<SalesLine>();for(long n=1;n<=25;n++){var row=new SalesLine();row.setOrderId(9007199254740993L);row.setOrderNo("000123456789012345678901");row.setItemId(n);row.setQuantity(1);row.setPrice(BigDecimal.TEN);row.setSettledAmount(new BigDecimal("8"));row.setTitle("=1+1");SalesAllocation.apply(List.of(row));lines.add(row);}
            var date=LocalDate.of(2026,10,21);when(context.getBean(DineSalesReportService.class).report(any())).thenReturn(new DineSalesReportService.Result(date,date,"06:00",lines,DineSalesReportService.summarize(lines),List.of(),List.of(),List.of(),List.of(),0));
            var response=new MockHttpServletResponse();context.getBean(DineReportingController.class).exportSales(new ReportQueryVO(),"detail",response);
            try(var book=WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))){var sheet=book.getSheetAt(0);assertEquals(25,sheet.getLastRowNum());var head=sheet.getRow(0);var row=sheet.getRow(1);
                for(int i=0;i<head.getLastCellNum();i++){var name=head.getCell(i).getStringCellValue();var cell=row.getCell(i);if(name.equals("订单内部ID"))assertEquals("9007199254740993",cell.getStringCellValue());if(name.equals("业务订单号"))assertEquals("000123456789012345678901",cell.getStringCellValue());if(name.equals("商品名称")){assertEquals(CellType.STRING,cell.getCellType());assertEquals("=1+1",cell.getStringCellValue());}if(name.equals("明细成本"))assertTrue(cell==null||cell.getCellType()==CellType.BLANK);assertNotEquals("会员ID",name);}
            }
        }
    }

    @Test void salaryWorkbookUsesDailyOrMonthlyRowsAndHandlesLocalDate() throws Exception {
        try(var context=new AnnotationConfigApplicationContext(Config.class)){
            login();when(context.getBean(SecurityFrameworkService.class).hasPermission("salary:report:export")).thenReturn(true);
            var date=LocalDate.of(2026,10,21);var first=DinePayrollReportService.calculate(date,3L,3,BigDecimal.ZERO);var second=DinePayrollReportService.calculate(date.plusDays(1),3L,7,BigDecimal.ZERO);
            var month=new PayrollRow();month.setMonth("2026-10");month.setMakerId(3L);month.setWorkDays(2);month.setCupCount(10);month.setBaseAmount(new BigDecimal("400"));month.setTierAmount(BigDecimal.ZERO);month.setTotalAmount(new BigDecimal("400"));
            when(context.getBean(DinePayrollReportService.class).report(any())).thenReturn(new DinePayrollReportService.Result(date,date.plusDays(1),List.of(first,second),List.of(month),0,0));
            for(String view:List.of("daily","monthly")){
                var response=new MockHttpServletResponse();context.getBean(DineReportingController.class).exportSalary(new ReportQueryVO(),view,response);
                try(var book=WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))){
                    var sheet=book.getSheetAt(0);assertEquals(view.equals("daily")?2:1,sheet.getLastRowNum());
                    assertEquals(view.equals("daily")?"3":"10",new DataFormatter().formatCellValue(sheet.getRow(1).getCell(4)));
                }
            }
        }
    }
}

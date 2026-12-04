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
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SalesAnalysisAuthorizationTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean SalesAnalysisService service() { return mock(SalesAnalysisService.class); }
        @Bean SalesAnalysisController controller(SalesAnalysisService service) { return new SalesAnalysisController(service); }
    }
    @BeforeEach void excelContext() { new cn.hutool.extra.spring.SpringUtil().postProcessBeanFactory(new org.springframework.beans.factory.support.DefaultListableBeanFactory()); }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void anonymousCannotQueryOrExportEvenIfPermissionServiceAllows() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test", "guest", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            when(context.getBean(SecurityFrameworkService.class).hasPermission(anyString())).thenReturn(true);
            var controller = context.getBean(SalesAnalysisController.class);
            assertThrows(AccessDeniedException.class, () -> controller.report(new SalesAnalysisQueryVO()));
            assertThrows(AccessDeniedException.class, () -> controller.export(new SalesAnalysisQueryVO(), new MockHttpServletResponse()));
            verifyNoInteractions(context.getBean(SalesAnalysisService.class));
        }
    }

    @Test void queryPermissionDoesNotGrantExport() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            login(); when(context.getBean(SecurityFrameworkService.class).hasPermission("order:analysis:query")).thenReturn(true);
            var controller = context.getBean(SalesAnalysisController.class); var query = new SalesAnalysisQueryVO();
            controller.report(query);
            assertThrows(AccessDeniedException.class, () -> controller.export(query, new MockHttpServletResponse()));
            verify(context.getBean(SalesAnalysisService.class)).report(query);
        }
    }

    @Test void workbookExportsAllRowsMetadataAndTextWithoutExecutingFormulas() throws Exception {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            login(); when(context.getBean(SecurityFrameworkService.class).hasPermission("order:analysis:export")).thenReturn(true);
            var lines = new ArrayList<SalesLine>();
            for (long id = 1; id <= 25; id++) {
                var line = new SalesLine(); line.setOrderId(9007199254740993L); line.setOrderNo("000123456789012345678901"); line.setItemId(id); line.setTitle("=1+1"); line.setQuantity(1); lines.add(line);
            }
            var summary = DineSalesReportService.summarize(lines);
            var result = new SalesAnalysisService.Result("2026-10-01", "2026-10-25", "06:00", null, null, summary, 0, 0,
                    List.of(), List.of(), List.of(), List.of(), Map.of(), Map.of(), List.of(), new SalesAnalysisService.Options(List.of(), List.of(), List.of(), List.of()), lines, lines.size());
            when(context.getBean(SalesAnalysisService.class).export(any())).thenReturn(result);
            var query = new SalesAnalysisQueryVO(); query.setView("detail"); query.setPageSize(1);
            var response = new MockHttpServletResponse(); context.getBean(SalesAnalysisController.class).export(query, response);
            try (var book = WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))) {
                assertEquals(2, book.getNumberOfSheets());
                assertEquals("统计口径", book.getSheetAt(0).getSheetName());
                var sheet = book.getSheetAt(1); assertEquals(25, sheet.getLastRowNum());
                var head = sheet.getRow(0); var row = sheet.getRow(1);
                for (int i = 0; i < head.getLastCellNum(); i++) {
                    var name = head.getCell(i).getStringCellValue(); var cell = row.getCell(i);
                    if (name.equals("订单内部ID")) assertEquals("9007199254740993", cell.getStringCellValue());
                    if (name.equals("商品名称")) { assertEquals(CellType.STRING, cell.getCellType()); assertEquals("=1+1", cell.getStringCellValue()); }
                    assertNotEquals("会员ID", name);
                }
            }
        }
    }

    private void login() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(7L).setUserType(2).setShopId(42L), "", List.of()));
    }
}

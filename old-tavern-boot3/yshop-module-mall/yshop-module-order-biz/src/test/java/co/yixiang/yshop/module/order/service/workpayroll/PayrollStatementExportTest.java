package co.yixiang.yshop.module.order.service.workpayroll;

import co.yixiang.yshop.module.order.controller.admin.workpayroll.PayrollStatementExportController;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.PayrollStatementDO;
import com.alibaba.excel.EasyExcel;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PayrollStatementExportTest {
    @Test void workbookKeepsDeltasButDoesNotCountDailySnapshotsTwice() throws Exception {
        var service=mock(PayrollStatementService.class);
        var first=row(1, "200", "FROZEN"); var second=row(2,"-20","DRAFT");
        when(service.exportStatements("2026-10",null)).thenReturn(List.of(first,second));
        var response=new MockHttpServletResponse();
        new PayrollStatementExportController(service).export("2026-10",null,response);
        assertTrue(response.getHeader("Content-Disposition").contains("2026-10"));
        List<Map<Integer,String>> monthly=EasyExcel.read(new ByteArrayInputStream(response.getContentAsByteArray())).sheet(0).doReadSync();
        assertEquals(1,monthly.size()); assertEquals("180",monthly.get(0).get(6)); assertEquals("含待确认金额",monthly.get(0).get(2));
        List<Map<Integer,String>> summary=EasyExcel.read(new ByteArrayInputStream(response.getContentAsByteArray())).sheet(1).doReadSync();
        assertEquals(2,summary.size()); assertEquals("-20",summary.get(1).get(4)); assertEquals("草稿（预计）",summary.get(1).get(3));
        List<Map<Integer,String>> daily=EasyExcel.read(new ByteArrayInputStream(response.getContentAsByteArray())).sheet(2).doReadSync();
        assertEquals(1,daily.size()); assertEquals("2",daily.get(0).get(2)); assertEquals("0",daily.get(0).get(5));
        List<Map<Integer,String>> work=EasyExcel.read(new ByteArrayInputStream(response.getContentAsByteArray())).sheet(3).doReadSync();
        assertEquals(1,work.size()); assertEquals("40",work.get(0).get(3));
    }

    @Test void exportRequiresBothQueryAndExportPermission() throws Exception {
        var method=PayrollStatementExportController.class.getMethod("export",String.class,Long.class,jakarta.servlet.http.HttpServletResponse.class);
        var permission=method.getAnnotation(PreAuthorize.class).value();
        assertTrue(permission.contains("salary:report:query")); assertTrue(permission.contains("salary:report:export"));
    }

    private PayrollStatementDO row(int revision,String base,String status) {
        var row=new PayrollStatementDO(); row.setEmployeeId(3L); row.setEmployeeName("王宁"); row.setMonth("2026-10");
        row.setRevision(revision); row.setStatus(status); row.setBaseAmount(new BigDecimal(base));
        row.setTierAmount(BigDecimal.ZERO); row.setRewardAmount(BigDecimal.ZERO); row.setTotalAmount(row.getBaseAmount());
        row.setSnapshot("{\"daily\":[{\"statDate\":\"2026-10-26\",\"workedHours\":5,\"cupCount\":0,\"baseAmount\":180,\"tierAmount\":0,\"totalAmount\":180}],\"attendance\":[{\"startTime\":\"2026-10-26 18:00:00\",\"endTime\":\"2026-10-26 23:00:00\",\"hourlyRate\":40}]}");
        return row;
    }
}

package co.yixiang.yshop.module.order.controller.admin.reporting;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.framework.excel.core.util.ExcelUtils;
import co.yixiang.yshop.module.order.service.accounting.*;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/order/reporting")
@RequiredArgsConstructor
@Validated
public class DineReportingController {
    private final DineSalesReportService sales;
    private final DinePayrollReportService payroll;

    @GetMapping("/sales")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:analysis:query')")
    public CommonResult<DineSalesReportService.Result> sales(@Valid ReportQueryVO query){return success(sales.report(query));}

    @GetMapping("/salary")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:report:query')")
    public CommonResult<DinePayrollReportService.Result> salary(@Valid ReportQueryVO query){return success(payroll.report(query));}

    @GetMapping("/sales/export")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('order:analysis:export')")
    public void exportSales(@Valid ReportQueryVO query,@RequestParam(defaultValue="detail") @Pattern(regexp="detail|product|table|server") String view,HttpServletResponse response)throws IOException{
        var result=sales.report(query);
        if("detail".equals(view)){ExcelUtils.write(response,"经营明细.xlsx","经营明细",SalesLine.class,result.lines());return;}
        var groups=switch(view){case "product"->result.products();case "table"->result.tables();default->result.servers();};
        var rows=groups.stream().map(group->ReportGroupExcelVO.from(group,"week".equals(query.getPeriod())?result.previousProducts().stream().filter(g->g.id().equals(group.id())).map(g->g.summary().quantity()).findFirst().orElse(0):null)).toList();
        ExcelUtils.write(response,"经营分组统计.xlsx","分组统计",ReportGroupExcelVO.class,rows);
    }

    @GetMapping("/salary/export")
    @PreAuthorize("isAuthenticated() and @ss.hasPermission('salary:report:export')")
    public void exportSalary(@Valid ReportQueryVO query,@RequestParam(defaultValue="daily") @Pattern(regexp="daily|monthly") String view,HttpServletResponse response)throws IOException{
        var result=payroll.report(query);ExcelUtils.write(response,"主调薪酬试算.xlsx","试算（非发薪凭证）",PayrollRow.class,"daily".equals(view)?result.daily():result.monthly());
    }
}

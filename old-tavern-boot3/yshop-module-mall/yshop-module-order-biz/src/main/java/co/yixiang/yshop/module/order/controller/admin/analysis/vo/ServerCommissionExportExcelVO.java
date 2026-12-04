package co.yixiang.yshop.module.order.controller.admin.analysis.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ServerCommissionExportExcelVO {
    @ExcelProperty("服务员 ID") private Long serverId;
    @ExcelProperty("引导订单数") private Integer orderCount;
    @ExcelProperty("引导下单金额") private BigDecimal guidedOrderAmount;
    @ExcelProperty("会员绑定数") private Long memberBindingCount;
}

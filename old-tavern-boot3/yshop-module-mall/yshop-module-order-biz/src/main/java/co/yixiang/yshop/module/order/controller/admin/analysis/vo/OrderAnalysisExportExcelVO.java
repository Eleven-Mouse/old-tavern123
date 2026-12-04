package co.yixiang.yshop.module.order.controller.admin.analysis.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class OrderAnalysisExportExcelVO {
    @ExcelProperty("下单时间") private LocalDateTime createTime;
    @ExcelProperty("订单号") private String orderId;
    @ExcelProperty("品类") private String categoryId;
    @ExcelProperty("单品") private String productName;
    @ExcelProperty("规格") private String spec;
    @ExcelProperty("数量") private Integer quantity;
    @ExcelProperty("成交金额") private BigDecimal amount;
    @ExcelProperty("桌号") private String tableCode;
    @ExcelProperty("服务员ID") private Long serverId;
}

package co.yixiang.yshop.module.voucher.controller.vo;

import com.alibaba.excel.annotation.ExcelIgnoreUnannotated;
import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@ExcelIgnoreUnannotated
public class VoucherReconciliationExcelVO {
    @ExcelProperty("流水ID") private Long id;
    @ExcelProperty("流水时间") private LocalDateTime createTime;
    @ExcelProperty("平台（当前主档）") private String platform;
    @ExcelProperty("券主档ID") private Long voucherCheckId;
    @ExcelProperty("券码") private String voucherCode;
    @ExcelProperty("券商品（当前主档）") private String productName;
    @ExcelProperty("券面金额（当前主档）") private BigDecimal voucherAmount;
    @ExcelProperty("主档校验状态（非核销凭证）") private Integer verifyStatus;
    @ExcelProperty("门店ID（当前订单）") private Long shopId;
    @ExcelProperty("订单内部ID") private Long orderId;
    @ExcelProperty("业务订单号") private String orderNo;
    @ExcelProperty("桌号") private String tableCode;
    @ExcelProperty("桌号来源") private String tableSource;
    @ExcelProperty("动作编号") private Integer action;
    @ExcelProperty("结果口径") private String resultLabel;
    @ExcelProperty("本次流水金额（登记不等于抵扣）") private BigDecimal amount;
    @ExcelProperty("动作前券状态") private Integer beforeStatus;
    @ExcelProperty("动作后券状态") private Integer afterStatus;
    @ExcelProperty("本次操作员工ID") private Long operatorId;
    @ExcelProperty("本地请求追踪号（非平台回执）") private String platformRequestId;
    @ExcelProperty("平台核销凭证") private String platformReceipt;
    @ExcelProperty("原因") private String reason;
    @ExcelProperty("关联信息说明") private String associationNote;
}

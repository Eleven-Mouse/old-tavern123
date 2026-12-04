package co.yixiang.yshop.module.voucher.controller.vo;
import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;
@Data public class VoucherImportExcelVO {
    @ExcelProperty("券码") private String voucherCode; @ExcelProperty("平台") private String platform;
    @ExcelProperty("商品名") private String productName; @ExcelProperty("金额") private BigDecimal voucherAmount;
    @ExcelProperty("有效期") private LocalDateTime expireTime;
}

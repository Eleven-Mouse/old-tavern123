package co.yixiang.yshop.module.order.dal.dataobject.workpayroll;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDate;

/** 工资核对与发放的追加记录，冲正通过引用原记录留痕。 */
@Data
@EqualsAndHashCode(callSuper=true)
@TableName("yshop_payroll_entry")
public class PayrollEntryDO extends BaseDO {
    @TableId private Long id;
    private Long statementId;
    private Long operatorId;
    private String action;
    private String reason;
    private BigDecimal amount;
    @JsonFormat(shape=JsonFormat.Shape.STRING,pattern="yyyy-MM-dd") private LocalDate paidDate;
    private String reference;
    private String requestId;
    private Long reversedEntryId;
}

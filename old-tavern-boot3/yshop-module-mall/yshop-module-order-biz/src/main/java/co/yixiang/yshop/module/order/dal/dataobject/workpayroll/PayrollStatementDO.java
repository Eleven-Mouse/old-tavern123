package co.yixiang.yshop.module.order.dal.dataobject.workpayroll;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper=true)
@TableName(value="yshop_payroll_statement",autoResultMap=true)
public class PayrollStatementDO extends BaseDO {
    @TableId private Long id;
    private Long shopId;
    private Long employeeId;
    private String employeeName;
    @TableField("stat_month") private String month;
    private Integer revision;
    private String status;
    private Integer version;
    private String fingerprint;
    private String snapshot;
    private BigDecimal baseAmount;
    private BigDecimal tierAmount;
    private BigDecimal rewardAmount;
    private BigDecimal totalAmount;
    private Long generatedBy;
    private Long approvedBy;
}

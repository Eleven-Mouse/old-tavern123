package co.yixiang.yshop.module.order.dal.dataobject.workpayroll;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper=true)
@TableName("yshop_payroll_profile")
public class PayrollProfileDO extends BaseDO {
    @TableId private Long id;
    private Long shopId;
    private Long employeeId;
    @JsonFormat(shape=JsonFormat.Shape.STRING,pattern="yyyy-MM-dd") private LocalDate effectiveFrom;
    private Boolean hourlyPay;
    private Boolean cupBonus;
    private String reason;
}

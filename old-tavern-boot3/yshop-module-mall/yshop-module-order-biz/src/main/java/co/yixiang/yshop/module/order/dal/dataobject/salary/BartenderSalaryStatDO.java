package co.yixiang.yshop.module.order.dal.dataobject.salary;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 主调按营业日汇总的出杯与薪酬快照。 */
@Data
@TableName("yshop_bartender_salary_stat")
public class BartenderSalaryStatDO {

    @TableId
    private Long id;
    private Long shopId;
    private Long makerId;
    private LocalDate statDate;
    private Integer cupCount;
    private BigDecimal baseAmount;
    private BigDecimal tierAmount;
    private BigDecimal totalAmount;

}

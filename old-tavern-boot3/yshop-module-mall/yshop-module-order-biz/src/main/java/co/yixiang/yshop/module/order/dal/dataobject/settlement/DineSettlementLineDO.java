package co.yixiang.yshop.module.order.dal.dataobject.settlement;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_dine_settlement_line")
public class DineSettlementLineDO extends BaseDO {
    @TableId private Long id;
    private Long settlementId;
    private Long orderId;
    private Integer orderVersion;
    private BigDecimal amount;
}

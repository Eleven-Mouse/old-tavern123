package co.yixiang.yshop.module.order.dal.dataobject.attribution;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_customer_order_attribution")
public class CustomerOrderAttributionDO extends BaseDO {
    @TableId private Long id;
    private Long orderId;
    private Long attributionId;
    private Long memberId;
    private Long employeeId;
    private java.time.LocalDate businessDate;
}

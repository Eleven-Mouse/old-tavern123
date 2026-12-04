package co.yixiang.yshop.module.order.dal.dataobject.accounting;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.*;

@Data
@EqualsAndHashCode(callSuper=true)
@TableName("yshop_dine_production_event")
public class DineProductionEventDO extends BaseDO {
    @TableId private Long id;
    private Long shopId;
    private Long orderId;
    private Long itemId;
    private Long productId;
    private String spec;
    private Long makerId;
    private Integer quantity;
    private String unitName;
    private LocalDateTime completedTime;
    private LocalDate businessDate;
    private String dayStart;
    private String requestKey;
}

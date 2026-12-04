package co.yixiang.yshop.module.order.dal.dataobject.storeorder;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("yshop_consumption_lottery_order")
public class ConsumptionLotteryOrderDO {
    @TableId(type = IdType.AUTO) private Long id;
    private Long orderId;
    private BigDecimal receivedAmount;
    private Integer customerCount;
    private BigDecimal thresholdAmount;
    private LocalDateTime confirmedAt;
    private LocalDateTime deadlineAt;
}

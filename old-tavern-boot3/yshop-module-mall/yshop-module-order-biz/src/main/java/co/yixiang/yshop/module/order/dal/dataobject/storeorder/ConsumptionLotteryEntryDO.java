package co.yixiang.yshop.module.order.dal.dataobject.storeorder;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("yshop_consumption_lottery_entry")
public class ConsumptionLotteryEntryDO {
    @TableId(type = IdType.AUTO) private Long id;
    private Long lotteryOrderId;
    private Long orderId;
    private Long memberId;
    private Integer qualified;
    private BigDecimal prizeAmount;
    private LocalDateTime drawnAt;
    private String grantStatus;
    private Long giftId;
    private Long grantLogId;
    private String grantError;
}

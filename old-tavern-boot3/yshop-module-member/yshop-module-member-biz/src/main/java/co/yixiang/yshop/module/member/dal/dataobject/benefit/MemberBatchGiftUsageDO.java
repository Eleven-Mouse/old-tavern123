package co.yixiang.yshop.module.member.dal.dataobject.benefit;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("yshop_member_batch_gift_usage")
public class MemberBatchGiftUsageDO {
    @TableId(type = IdType.AUTO) private Long id;
    private Long memberId;
    private Long orderId;
    private Long batchId;
    private Long giftId;
    private BigDecimal amount;
    private BigDecimal returnedAmount;
    private LocalDateTime expireTime;
}

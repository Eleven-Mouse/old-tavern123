package co.yixiang.yshop.module.member.dal.dataobject.benefit;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_member_gift_usage")
public class MemberGiftUsageDO extends BaseDO {
    @TableId private Long id;
    private Long memberId;
    private Long orderId;
    private Long giftId;
    private BigDecimal amount;
    private LocalDateTime expireTime;
}

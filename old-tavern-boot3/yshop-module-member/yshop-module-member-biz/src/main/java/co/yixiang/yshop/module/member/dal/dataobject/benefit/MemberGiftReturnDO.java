package co.yixiang.yshop.module.member.dal.dataobject.benefit;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_member_gift_return")
public class MemberGiftReturnDO extends BaseDO {
    @TableId private Long id;
    private Long memberId;
    private Long orderId;
    private BigDecimal amount;
    private BigDecimal usableAmount;
    private BigDecimal expiredAmount;
    /** 0 处理中、1 已按原来源返还、2 待人工核对。 */
    private Integer status;
    private String reason;
    private Long operatorId;
}

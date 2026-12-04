package co.yixiang.yshop.module.member.dal.dataobject.benefit;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/** 会员权益使用审计；金额仅记录订单优惠，不代表资金余额。 */
@TableName("yshop_member_benefit_log")
@Data
public class MemberBenefitLogDO {
    @TableId private Long id;
    private Long memberId;
    private Integer benefitType;
    private Long orderId;
    private Long benefitConfigId;
    private Long drinkRedeemOrderId;
    private String value;
    private Long operatorId;
    private String remark;
    private LocalDateTime createTime;
}

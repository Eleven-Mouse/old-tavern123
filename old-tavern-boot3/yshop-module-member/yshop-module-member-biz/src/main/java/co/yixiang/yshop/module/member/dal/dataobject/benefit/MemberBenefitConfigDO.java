package co.yixiang.yshop.module.member.dal.dataobject.benefit;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/** 会员权益配置，不包含充值或资金余额。 */
@TableName("yshop_member_benefit_config")
@Data
@EqualsAndHashCode(callSuper = true)
public class MemberBenefitConfigDO extends BaseDO {
    @TableId
    private Long id;
    private Integer benefitType;
    private String name;
    private String content;
    /** 赠饮权益适用商品；仅权益类型为赠饮时使用。 */
    private Long drinkProductId;
    /** 生日礼自动发放额度；仅权益类型为生日礼时使用。 */
    private BigDecimal birthdayGiftAmount;
    /** 生日礼有效天数；仅权益类型为生日礼时使用。 */
    private Integer birthdayValidDays;
    private Integer status;
    private Integer sort;
}

package co.yixiang.yshop.module.member.dal.dataobject.benefit;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 会员促销权益额度，不是储值余额。 */
@TableName("yshop_member_gift")
@Data
@EqualsAndHashCode(callSuper = true)
public class MemberGiftDO extends BaseDO {
    @TableId
    private Long id;
    private Long memberId;
    private String requestId;
    private BigDecimal amount;
    private BigDecimal remainAmount;
    private Integer source;
    /** 自动发放所关联的权益配置；人工登记为空。 */
    private Long benefitConfigId;
    /** 自动发放日期，用于同一规则同一会员的幂等控制。 */
    private LocalDate grantDate;
    private String reason;
    private LocalDateTime expireTime;
    /** 0 生效、1 用完、2 过期、3 未使用部分已撤销 */
    private Integer status;
    /** 0 未提醒、1 已提醒 7 天、2 已提醒 3 天、3 已提醒 1 天、4 已提醒当天 */
    private Integer reminded;
}

package co.yixiang.yshop.module.member.dal.dataobject.benefit;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_member_expiry_subscription")
public class MemberExpirySubscriptionDO extends BaseDO {
    @TableId private Long id;
    private Long memberId;
    private Boolean smsEnabled;
    /** 小程序订阅为单次授权；发送前原子置为 false。 */
    private Boolean wechatReady;
    private String wechatTemplateId;
}

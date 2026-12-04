package co.yixiang.yshop.module.member.dal.dataobject.benefit;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_member_expiry_notice")
public class MemberExpiryNoticeDO extends BaseDO {
    @TableId private Long id;
    private String kind;
    private Long benefitId;
    private Long memberId;
    private LocalDateTime expireTime;
    private Integer reminderDays;
    private String channel;
    /** 0 处理中、1 已提交渠道、2 失败、3 无可用授权。 */
    private Integer status;
    private Long channelLogId;
    private String errorCode;
}

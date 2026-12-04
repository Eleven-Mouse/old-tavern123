package co.yixiang.yshop.module.order.dal.dataobject.socialreward;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper=true)
@TableName("yshop_social_reward_evidence")
public class SocialRewardEvidenceDO extends BaseDO {
    @TableId private Long id;
    private Long shopId;
    private Long employeeId;
    private String fileUrl;
    private String contentHash;
}

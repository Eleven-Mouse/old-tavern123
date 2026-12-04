package co.yixiang.yshop.module.order.dal.dataobject.socialreward;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper=true)
@TableName("yshop_social_reward_activity")
public class SocialRewardActivityDO extends BaseDO {
    @TableId private Long id;
    private Long shopId;
    private String title;
    private String requirements;
    private java.math.BigDecimal rewardAmount;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING,pattern="yyyy-MM-dd")
    private java.time.LocalDate startDate;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING,pattern="yyyy-MM-dd")
    private java.time.LocalDate endDate;
    private Boolean enabled;
    private Integer version;
}

package co.yixiang.yshop.module.member.dal.dataobject.benefit;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

@TableName("yshop_member_level") @Data @EqualsAndHashCode(callSuper = true)
public class MemberLevelDO extends BaseDO {
    @TableId private Long id;
    private String name;
    private Integer level;
    private String icon;
    private String upgradeCondition;
    private BigDecimal discount;
    private String remark;
}

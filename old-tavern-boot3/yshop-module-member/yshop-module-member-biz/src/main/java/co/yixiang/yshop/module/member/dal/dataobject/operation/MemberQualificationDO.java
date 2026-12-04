package co.yixiang.yshop.module.member.dal.dataobject.operation;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

@Data
@TableName("yshop_member_qualification")
public class MemberQualificationDO {
    @TableId(type = IdType.INPUT) private Long id;
    @TableField(updateStrategy = FieldStrategy.ALWAYS) private Long levelId;
    private String levelName;
    private java.math.BigDecimal discount;
    @TableField(updateStrategy = FieldStrategy.ALWAYS) private java.time.LocalDateTime expireTime;
    private Long operationId;
    private Integer version;
}


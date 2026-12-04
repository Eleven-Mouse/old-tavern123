package co.yixiang.yshop.module.member.dal.dataobject.benefit;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("yshop_member_tag_definition")
public class MemberTagDefinitionDO {
    @TableId private Long id;
    private String name;
    private Boolean customerVisible;
    private Boolean enabled;
    private Integer version;
    private Long operatorId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

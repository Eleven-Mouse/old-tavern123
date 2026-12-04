package co.yixiang.yshop.module.member.dal.dataobject.benefit;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("yshop_member_tag_definition_log")
public class MemberTagDefinitionLogDO {
    @TableId private Long id;
    private Long definitionId;
    private String beforePayload;
    private String payload;
    private Long operatorId;
    private LocalDateTime createTime;
}

package co.yixiang.yshop.module.member.dal.dataobject.benefit;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@TableName("yshop_member_tag")
@Data
public class MemberTagDO {
    @TableId private Long id;
    private Long memberId;
    private Long definitionId;
    private String tag;
    private Boolean customerVisible;
}

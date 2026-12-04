package co.yixiang.yshop.module.member.dal.dataobject.operation;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

@Data
@TableName("yshop_member_drink_use")
public class MemberDrinkUseDO {
    @TableId(type = IdType.AUTO) private Long id;
    private Long memberId;
    private Long grantId;
    private Long orderId;
    private String requestId;
    private Long batchId;
    private Long giftItemId;
    private Integer returned;
}


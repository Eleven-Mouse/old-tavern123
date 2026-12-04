package co.yixiang.yshop.module.member.dal.dataobject.operation;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

@Data
@TableName("yshop_member_drink_grant")
public class MemberDrinkGrantDO {
    @TableId(type = IdType.AUTO) private Long id;
    private Long memberId;
    private Long configId;
    private Long productId;
    private String name;
    private Integer quantity;
    private Integer remaining;
    private java.time.LocalDateTime expireTime;
    private Long operationId;
}


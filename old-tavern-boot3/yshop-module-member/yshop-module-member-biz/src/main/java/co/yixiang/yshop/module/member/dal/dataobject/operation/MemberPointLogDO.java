package co.yixiang.yshop.module.member.dal.dataobject.operation;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

@Data
@TableName("yshop_member_point_log")
public class MemberPointLogDO {
    @TableId(type = IdType.AUTO) private Long id;
    private String requestId;
    private Long memberId;
    private Long delta;
    private Long beforePoints;
    private Long afterPoints;
    private Long remaining;
    private Long sourceId;
    private String allocations;
    private String reason;
    private Long operatorId;
    private java.time.LocalDateTime expireTime;
    private Long expiryOperatorId;
    private String expiryReason;
    private java.time.LocalDateTime expirySetTime;
    private java.time.LocalDateTime createTime;
}


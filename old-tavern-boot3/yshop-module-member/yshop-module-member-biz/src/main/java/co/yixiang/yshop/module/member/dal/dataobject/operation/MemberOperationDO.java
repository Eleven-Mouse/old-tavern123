package co.yixiang.yshop.module.member.dal.dataobject.operation;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

@Data
@TableName("yshop_member_operation")
public class MemberOperationDO {
    @TableId(type = IdType.AUTO) private Long id;
    private String requestId;
    private Long memberId;
    private String action;
    private String payload;
    private String beforePayload;
    private Long sourceId;
    private Long operatorId;
    private java.time.LocalDateTime createTime;
}


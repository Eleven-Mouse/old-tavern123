package co.yixiang.yshop.module.member.dal.dataobject.bottle;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data @TableName("yshop_bottle_storage")
public class BottleStorageDO {
    @TableId(type = IdType.AUTO) private Long id;
    private Long memberId;
    private String name;
    private String specification;
    private String photo;
    private Integer initialQuantity;
    private Integer remainingQuantity;
    private LocalDateTime expireTime;
    private String remark;
    private Long operatorId;
    private LocalDateTime createTime;
    private String requestId;
}

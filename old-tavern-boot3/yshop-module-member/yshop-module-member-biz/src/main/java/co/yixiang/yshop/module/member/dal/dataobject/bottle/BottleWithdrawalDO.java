package co.yixiang.yshop.module.member.dal.dataobject.bottle;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data @TableName("yshop_bottle_withdrawal")
public class BottleWithdrawalDO {
    @TableId(type = IdType.AUTO) private Long id;
    private Long storageId;
    private Long memberId;
    private Integer quantity;
    private Long operatorId;
    private LocalDateTime createTime;
    private String requestId;
}

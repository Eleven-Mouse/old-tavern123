package co.yixiang.yshop.module.order.dal.dataobject.storeorder;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("yshop_kitchen_print_task")
public class KitchenPrintTaskDO {
    @TableId(type = IdType.AUTO) private Long id;
    private Long orderId;
    private Long batchId;
    private Long originalBatchId;
    private Long originalTaskId;
    private String requestId;
    private String reason;
    private String snapshot;
    private String state;
    private String claimToken;
    private Long claimOwner;
    private LocalDateTime claimedAt;
    private Long operatorId;
    private String errorMessage;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

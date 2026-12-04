package co.yixiang.yshop.module.score.dal.dataobject.offline;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

@Data
@TableName("yshop_score_stock_log")
public class GiftStockLogDO {
    @TableId(type = IdType.AUTO) private Long id;
    private Long productId;
    private String requestId;
    private String payload;
    private Long redemptionId;
    private Integer quantity;
    private String reason;
    private Long operatorId;
    private java.time.LocalDateTime createTime;
}


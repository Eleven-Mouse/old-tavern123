package co.yixiang.yshop.module.score.dal.dataobject.offline;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

@Data
@TableName("yshop_score_offline_redemption")
public class OfflineRedemptionDO {
    @TableId(type = IdType.AUTO) private Long id;
    private String requestId;
    private Long memberId;
    private Long productId;
    private String title;
    private Integer quantity;
    private Integer unitPoints;
    private Long totalPoints;
    private Long pointLogId;
    private Integer status;
    private String reason;
    private String cancelReason;
    private Long operatorId;
    private Long deliveryOperatorId;
    private java.time.LocalDateTime createTime;
    private java.time.LocalDateTime deliveryTime;
    private Boolean restocked;
}


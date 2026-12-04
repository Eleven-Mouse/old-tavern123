package co.yixiang.yshop.module.order.dal.dataobject.production;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("yshop_dine_serving_event")
public class DineServingEventDO {
    @TableId private Long id;
    private Long orderId;
    private Long batchId;
    private Long itemId;
    private Long productId;
    private String spec;
    private Integer quantity;
    private Long operatorId;
    private String requestId;
    private String requestHash;
    private LocalDateTime servedTime;
}

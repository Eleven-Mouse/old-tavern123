package co.yixiang.yshop.module.order.dal.dataobject.storeorder;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("yshop_dine_order_batch")
public class DineOrderBatchDO {
    @TableId(type = IdType.AUTO) private Long id;
    private Long orderId;
    private Integer batchNo;
    private String requestId;
    private String requestHash;
    private Long tableId;
    private String sessionHash;
    private Long memberId;
    private Long operatorId;
    private String channel;
    private String remark;
    /** 提交时的商品、数量、成交价和备注快照，调整明细不覆盖原记录。 */
    private String submittedItems;
    private Integer state;
    private BigDecimal originalAmount;
    private BigDecimal discountRate;
    private Integer couponId;
    private BigDecimal couponAmount;
    private BigDecimal payableAmount;
    private BigDecimal manualDiscount;
    private BigDecimal giftAmount;
    private Long attributionId;
    private Long attributionEmployeeId;
    private java.time.LocalDate businessDate;
    private LocalDateTime createTime;
    private LocalDateTime servedTime;
}

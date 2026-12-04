package co.yixiang.yshop.module.order.dal.dataobject.settlement;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_dine_settlement")
public class DineSettlementDO extends BaseDO {
    @TableId private Long id;
    private String settlementNo;
    private String requestId;
    private Long shopId;
    private Long tableId;
    private Long tableSessionId;
    private String sessionHash;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String activeKey;
    private String status;
    private String payType;
    private String channel;
    private BigDecimal amount;
    private LocalDateTime paidTime;
    private Long operatorId;
}

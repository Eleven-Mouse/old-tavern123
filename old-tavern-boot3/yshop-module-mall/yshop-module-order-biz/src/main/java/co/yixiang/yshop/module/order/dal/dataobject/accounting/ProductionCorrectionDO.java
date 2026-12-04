package co.yixiang.yshop.module.order.dal.dataobject.accounting;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_dine_production_correction")
public class ProductionCorrectionDO extends BaseDO {
    @TableId private Long id;
    private Long eventId;
    private Long shopId;
    private Long operatorId;
    private String requestId;
    private String sourceVersion;
    private String reason;
    private String beforeData;
    private String afterData;
}

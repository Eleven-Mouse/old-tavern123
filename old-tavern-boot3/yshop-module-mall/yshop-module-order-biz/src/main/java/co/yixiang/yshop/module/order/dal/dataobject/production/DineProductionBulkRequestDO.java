package co.yixiang.yshop.module.order.dal.dataobject.production;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;

@TableName("yshop_dine_production_bulk_request")
@Data
@EqualsAndHashCode(callSuper = true)
public class DineProductionBulkRequestDO extends BaseDO {
    @TableId private Long id;
    private String requestId;
    private String requestHash;
    private Long operatorId;
    private Long shopId;
    private Long tableId;
    private Long businessSessionId;
    private String action;
    private Integer quantity;
    private String scopeJson;
    private String resultJson;
    private LocalDateTime completedTime;
}

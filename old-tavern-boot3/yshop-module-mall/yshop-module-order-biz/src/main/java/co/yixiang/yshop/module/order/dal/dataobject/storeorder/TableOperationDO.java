package co.yixiang.yshop.module.order.dal.dataobject.storeorder;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_table_operation")
public class TableOperationDO extends BaseDO {
    @TableId private Long id;
    private String requestId;
    private Long operatorId;
    private String requestData;
    private String action;
    private Long sourceTableId;
    private Long targetTableId;
    private String reason;
    private String beforeData;
    private String afterData;
    private Long resultOrderId;
}

package co.yixiang.yshop.module.store.dal.dataobject.table;

import com.baomidou.mybatisplus.annotation.*;
import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import lombok.*;

/**
 * 桌台操作日志 DO
 *
 * @author yshop
 */
@TableName("yshop_table_log")
@KeySequence("yshop_table_log_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TableLogDO extends BaseDO {

    /**
     * 日志id
     */
    @TableId
    private Long id;
    /**
     * 桌台id
     */
    private Long tableId;
    /**
     * 操作：1开台/2换桌/3并桌/4分桌/5清台/6重置桌码
     *
     * 枚举 {@link co.yixiang.yshop.module.store.enums.TableActionEnum}
     */
    private Integer action;
    /**
     * 换桌/并桌源桌id（可空）
     */
    private Long fromTableId;
    /**
     * 关联订单id（可空）
     */
    private Long orderId;
    /**
     * 操作人id
     */
    private Long operatorId;
    /**
     * 原因
     */
    private String reason;

}

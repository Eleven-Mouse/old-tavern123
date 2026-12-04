package co.yixiang.yshop.module.order.dal.dataobject.storeorder;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 堂食顾客提交请求的幂等记录。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_dine_request")
public class DineRequestDO extends BaseDO {

    @TableId
    private Long id;
    private String requestId;
    private Long tableId;
    private String operation;
    private String orderId;

}

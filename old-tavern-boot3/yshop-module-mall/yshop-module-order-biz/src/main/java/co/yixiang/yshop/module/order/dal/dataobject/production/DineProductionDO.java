package co.yixiang.yshop.module.order.dal.dataobject.production;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_dine_production")
public class DineProductionDO extends BaseDO {
    @TableId private Long id;
    private Long orderId;
    private Long itemId;
    private Long productId;
    private String spec;
    private Integer making;
    private Integer ready;
    private Integer served;
}


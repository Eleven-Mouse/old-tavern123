package co.yixiang.yshop.module.order.dal.dataobject.accounting;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper=true)
@TableName("yshop_dine_item_snapshot")
public class DineItemSnapshotDO extends BaseDO {
    @TableId(type=IdType.INPUT) private Long itemId;
    private Long productId;
    private String spec;
    private BigDecimal unitCost;
    private String categoryId;
    private String unitName;
    private Integer inheritedOutput = 0;
}

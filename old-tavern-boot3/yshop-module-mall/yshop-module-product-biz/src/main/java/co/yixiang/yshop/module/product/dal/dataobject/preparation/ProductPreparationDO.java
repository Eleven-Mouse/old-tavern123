package co.yixiang.yshop.module.product.dal.dataobject.preparation;
import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_product_preparation")
public class ProductPreparationDO extends BaseDO {
    @TableId private Long id;
    private Long productId;
    private String steps;
}


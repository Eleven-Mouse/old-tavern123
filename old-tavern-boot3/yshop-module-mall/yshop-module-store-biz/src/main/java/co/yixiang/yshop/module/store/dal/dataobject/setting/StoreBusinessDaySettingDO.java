package co.yixiang.yshop.module.store.dal.dataobject.setting;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_store_business_day_setting")
public class StoreBusinessDaySettingDO extends BaseDO {
    @TableId private Long id;
    private Long shopId;
    private String businessDayStart;
}

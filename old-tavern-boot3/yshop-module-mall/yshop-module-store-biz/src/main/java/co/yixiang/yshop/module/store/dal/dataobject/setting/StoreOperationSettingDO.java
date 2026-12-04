package co.yixiang.yshop.module.store.dal.dataobject.setting;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 门店运营提醒配置，不保存支付、平台等敏感凭证。 */
@TableName("yshop_store_operation_setting")
@Data
@EqualsAndHashCode(callSuper = true)
public class StoreOperationSettingDO extends BaseDO {
    @TableId
    private Long id;
    private Long shopId;
    private String openingTime;
    private String closingTime;
    private Boolean orderReminderEnabled;
    private Boolean backupReminderEnabled;
    private String currencyUnit;
    private Boolean popupNotificationEnabled;
    private Boolean smsNotificationEnabled;
    private Boolean wechatNotificationEnabled;
}

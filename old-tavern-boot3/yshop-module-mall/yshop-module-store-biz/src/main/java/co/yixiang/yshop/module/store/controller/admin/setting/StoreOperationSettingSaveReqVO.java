package co.yixiang.yshop.module.store.controller.admin.setting;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class StoreOperationSettingSaveReqVO {
    @NotNull private Long shopId;
    @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "营业开始时间格式应为 HH:mm")
    private String openingTime;
    @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "营业结束时间格式应为 HH:mm")
    private String closingTime;
    @NotNull private Boolean orderReminderEnabled;
    @NotNull private Boolean backupReminderEnabled;
    @NotBlank private String currencyUnit;
    @NotNull private Boolean popupNotificationEnabled;
    @NotNull private Boolean smsNotificationEnabled;
    @NotNull private Boolean wechatNotificationEnabled;
}

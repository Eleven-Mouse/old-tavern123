package co.yixiang.yshop.module.store.controller.admin.setting;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class StoreBusinessScheduleVO extends StoreOperationSettingSaveReqVO {
    @NotBlank @Pattern(regexp = "([01]\\d|2[0-3]):[0-5]\\d", message = "营业日分界时间格式应为 HH:mm")
    private String businessDayStart;

    @Override @Positive
    public Long getShopId() { return super.getShopId(); }

    @AssertTrue(message = "营业开始和结束时间不能相同")
    public boolean isOpeningRangeValid() {
        return getOpeningTime() == null || !getOpeningTime().equals(getClosingTime());
    }
}

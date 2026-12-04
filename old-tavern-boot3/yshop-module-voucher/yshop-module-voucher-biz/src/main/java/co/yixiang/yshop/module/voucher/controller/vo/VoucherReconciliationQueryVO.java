package co.yixiang.yshop.module.voucher.controller.vo;

import co.yixiang.yshop.framework.common.pojo.PageParam;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
public class VoucherReconciliationQueryVO extends PageParam {
    @Pattern(regexp = "douyin|dianping|meituan|other", message = "请选择有效平台")
    private String platform;
    @Positive private Long operatorId;
    @Size(max = 50) private String tableCode;
    @Min(1) @Max(5) private Integer action;
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") private LocalDateTime startTime;
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") private LocalDateTime endTime;

    @AssertTrue(message = "流水开始时间不能晚于结束时间")
    public boolean isTimeRangeValid() {
        return startTime == null || endTime == null || !startTime.isAfter(endTime);
    }
}

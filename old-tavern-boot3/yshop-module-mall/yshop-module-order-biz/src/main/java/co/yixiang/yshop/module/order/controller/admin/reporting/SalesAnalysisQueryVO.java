package co.yixiang.yshop.module.order.controller.admin.reporting;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SalesAnalysisQueryVO extends ReportQueryVO {
    @Pattern(regexp="today|yesterday|thisWeek|lastWeek|thisMonth|lastMonth|custom")
    private String preset = "thisWeek";
    @Pattern(regexp="week|month|product|table|server|detail")
    private String view = "week";
    @Pattern(regexp="hot|slow")
    private String sort = "hot";
    @Min(1) @Max(1000000) private int pageNo = 1;
    @Min(1) @Max(100) private int pageSize = 20;
    @AssertTrue(message="自定义营业日必须选择完整日期范围")
    public boolean isCustomRangeValid() {
        return !"custom".equals(preset) || getStartDate() != null && getEndDate() != null;
    }
}

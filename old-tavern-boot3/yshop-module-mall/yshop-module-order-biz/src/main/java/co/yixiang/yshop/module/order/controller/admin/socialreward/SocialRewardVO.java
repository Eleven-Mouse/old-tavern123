package co.yixiang.yshop.module.order.controller.admin.socialreward;

import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import com.alibaba.excel.annotation.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDate;

public class SocialRewardVO {
    public record ActivityRequest(@Positive Long id, @Positive Long shopId,
            @NotBlank @Size(max=100) String title, @NotBlank @Size(max=1000) String requirements,
            @NotNull @DecimalMin("0.01") @DecimalMax("999999.99") @Digits(integer=6,fraction=2) BigDecimal rewardAmount,
            @NotNull @JsonFormat(shape=JsonFormat.Shape.STRING,pattern="yyyy-MM-dd") LocalDate startDate,
            @NotNull @JsonFormat(shape=JsonFormat.Shape.STRING,pattern="yyyy-MM-dd") LocalDate endDate,
            @NotNull Boolean enabled, @PositiveOrZero Integer expectedVersion) {}
    public record SubmitRequest(@NotNull @Positive Long activityId, @NotNull @Positive Long evidenceId,
            @Size(max=500) String note) {}
    public record ReviewRequest(@Positive Long shopId, @NotNull Boolean approved,
            @Size(max=500) String reason) {}
    @Data @EqualsAndHashCode(callSuper=true)
    public static class Query extends ReportQueryVO {
        @Positive private Long employeeId;
        @Positive private Long activityId;
        @Min(0) @Max(2) private Integer status;
    }
    @Data @ExcelIgnoreUnannotated
    public static class Summary {
        @ExcelProperty("员工ID") private Long employeeId;
        @ExcelProperty("待审核次数") private long pendingCount;
        @ExcelProperty("已通过次数") private long approvedCount;
        @ExcelProperty("已驳回次数") private long rejectedCount;
        @ExcelProperty("已通过奖励（元）") private BigDecimal rewardAmount;
    }
}

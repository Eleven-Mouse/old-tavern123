package co.yixiang.yshop.module.order.controller.admin.workpayroll;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class WorkPayrollVO {
    private WorkPayrollVO() {}

    public record RateRequest(@NotNull @Positive Long shopId, @NotNull @Positive Long employeeId,
            @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal hourlyRate,
            @NotNull @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using = com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer.class) LocalDateTime effectiveFrom) {}

    public record AttendanceRequest(Long id, @NotNull @Positive Long shopId,
            @NotNull @Positive Long employeeId,
            @NotNull @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using = com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer.class) LocalDateTime startTime,
            @NotNull @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using = com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer.class) LocalDateTime endTime,
            @PositiveOrZero Integer expectedVersion, @NotBlank @Size(max = 500) String reason) {}

    public record ConfirmRequest(@NotNull @Positive Long shopId,
            @NotNull @PositiveOrZero Integer expectedVersion) {}
}

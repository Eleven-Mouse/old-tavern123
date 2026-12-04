package co.yixiang.yshop.module.order.controller.admin.workpayroll;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public final class PayrollStatementVO {
    private PayrollStatementVO() {}
    public record Generate(@NotNull @Positive Long employeeId,
            @NotBlank @Pattern(regexp="\\d{4}-(0[1-9]|1[0-2])") String month) {}
    public record Profile(@NotNull @Positive Long employeeId, @NotNull LocalDate effectiveFrom,
            @NotNull Boolean hourlyPay, @NotNull Boolean cupBonus, @NotBlank @Size(max=500) String reason) {}
    public record Action(@NotNull @PositiveOrZero Integer version, @NotBlank @Size(max=500) String reason) {}
    public record Payment(@NotBlank @Size(max=64) String requestId,
            @NotNull @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal amount,
            @NotNull LocalDate paidDate, @NotBlank @Size(max=200) String reference,
            @NotBlank @Size(max=500) String reason) {}
    public record Reverse(@NotBlank @Size(max=64) String requestId, @NotBlank @Size(max=500) String reason) {}
}

package co.yixiang.yshop.module.member.controller.admin.benefit.vo;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class MemberBenefitConfigSaveReqVO {
    private Long id;
    @NotNull @Min(1) @Max(4)
    private Integer benefitType;
    @NotBlank
    private String name;
    @NotBlank
    private String content;
    @DecimalMin("0.01")
    private BigDecimal birthdayGiftAmount;
    @Min(1) @Max(365)
    private Integer birthdayValidDays;
    @NotNull @Min(0) @Max(1)
    private Integer status;
    @NotNull @Min(0)
    private Integer sort;

    @AssertTrue(message = "生日礼必须配置发放额度和有效天数")
    public boolean isBirthdayGiftConfigValid() {
        return !Integer.valueOf(3).equals(benefitType)
                || (birthdayGiftAmount != null && birthdayGiftAmount.signum() > 0
                && birthdayValidDays != null && birthdayValidDays > 0);
    }
}

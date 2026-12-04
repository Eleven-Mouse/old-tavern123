package co.yixiang.yshop.module.member.controller.admin.benefit.vo;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import java.math.BigDecimal;
@Data public class MemberLevelSaveReqVO {
    private Long id;
    @NotBlank private String name;
    @NotNull private Integer level;
    @NotNull @DecimalMin("0.01") @DecimalMax("1.00") private BigDecimal discount;
    private String icon;
    @NotBlank @Pattern(regexp = "\\d+(\\.\\d{1,2})?", message = "累计实付门槛必须是非负金额")
    private String upgradeCondition;
    private String remark;
}

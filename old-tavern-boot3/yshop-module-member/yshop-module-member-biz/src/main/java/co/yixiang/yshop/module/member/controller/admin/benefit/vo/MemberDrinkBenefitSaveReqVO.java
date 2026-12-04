package co.yixiang.yshop.module.member.controller.admin.benefit.vo;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class MemberDrinkBenefitSaveReqVO {
    private Long id;
    @NotBlank private String name;
    @NotBlank private String content;
    @NotNull @Min(1) private Long drinkProductId;
    @NotNull @Min(0) @Max(1) private Integer status;
    @NotNull @Min(0) private Integer sort;
}

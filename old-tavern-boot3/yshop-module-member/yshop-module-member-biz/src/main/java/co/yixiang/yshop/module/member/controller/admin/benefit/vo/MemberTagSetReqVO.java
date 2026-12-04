package co.yixiang.yshop.module.member.controller.admin.benefit.vo;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.util.List;

@Data
public class MemberTagSetReqVO {
    @NotNull private Long memberId;
    @NotNull @jakarta.validation.constraints.Size(max = 20) private List<@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 30) String> tags;
    private Integer version;
}

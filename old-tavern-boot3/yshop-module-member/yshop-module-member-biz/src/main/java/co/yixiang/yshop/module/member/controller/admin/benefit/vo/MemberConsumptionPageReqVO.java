package co.yixiang.yshop.module.member.controller.admin.benefit.vo;

import co.yixiang.yshop.framework.common.pojo.PageParam;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class MemberConsumptionPageReqVO extends PageParam {
    @NotNull @Min(1) private Long memberId;
}

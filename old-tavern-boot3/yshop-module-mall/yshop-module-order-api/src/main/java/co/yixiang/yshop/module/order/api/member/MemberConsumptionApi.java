package co.yixiang.yshop.module.order.api.member;

import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** 会员已结账堂食消费的只读查询，调用方负责校验会员访问权限。 */
public interface MemberConsumptionApi {
    PageResult<MemberConsumptionDTO> getPage(@NotNull @Min(1) Long memberId, @NotNull @Valid PageParam page);
}

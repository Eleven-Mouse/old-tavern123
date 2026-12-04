package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitLogMapper;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitLogDO;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.order.api.member.MemberConsumptionApi;
import co.yixiang.yshop.module.order.api.member.MemberConsumptionDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.stream.Collectors;

import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.member.enums.ErrorCodeConstants.USER_NOT_EXISTS;

@Service
public class MemberConsumptionQueryService {
    @Resource private MemberConsumptionApi consumptionApi;
    @Resource private MemberBenefitLogMapper benefitLogMapper;
    @Resource private MemberUserMapper memberUserMapper;

    /** 只暴露权益类型和值，内部赠饮原因与操作人不进入顾客消费记录。 */
    public record BenefitUsage(Integer type, String value) {}
    public record Consumption(MemberConsumptionDTO order, List<BenefitUsage> benefits) {}

    @Transactional(readOnly = true)
    public PageResult<Consumption> getPage(Long memberId, PageParam page) {
        if (memberId == null || memberId <= 0 || memberUserMapper.selectById(memberId) == null) throw exception(USER_NOT_EXISTS);
        var orders = consumptionApi.getPage(memberId, page);
        if (orders.getList().isEmpty()) return new PageResult<>(List.of(), orders.getTotal());
        var ids = orders.getList().stream().map(MemberConsumptionDTO::getOrderId).toList();
        var benefits = benefitLogMapper.selectForOrders(memberId, ids).stream().collect(Collectors.groupingBy(
                MemberBenefitLogDO::getOrderId,
                Collectors.mapping(log -> new BenefitUsage(log.getBenefitType(), log.getValue()), Collectors.toList())));
        return new PageResult<>(orders.getList().stream().map(order -> new Consumption(
                order, benefits.getOrDefault(order.getOrderId(), List.of()))).toList(), orders.getTotal());
    }
}

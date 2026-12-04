package co.yixiang.yshop.module.member.dal.mysql.benefit;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.mybatis.core.query.LambdaQueryWrapperX;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberBenefitLogPageReqVO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitLogDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface MemberBenefitLogMapper extends BaseMapperX<MemberBenefitLogDO> {
    default List<MemberBenefitLogDO> selectForOrders(Long memberId, List<Long> orderIds) {
        if (orderIds.isEmpty()) return List.of();
        return selectList(new LambdaQueryWrapperX<MemberBenefitLogDO>()
                .eq(MemberBenefitLogDO::getMemberId, memberId)
                .in(MemberBenefitLogDO::getOrderId, orderIds)
                .orderByAsc(MemberBenefitLogDO::getId));
    }
    default PageResult<MemberBenefitLogDO> selectPage(MemberBenefitLogPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<MemberBenefitLogDO>()
                .eqIfPresent(MemberBenefitLogDO::getMemberId, reqVO.getMemberId())
                .eqIfPresent(MemberBenefitLogDO::getOrderId, reqVO.getOrderId())
                .betweenIfPresent(MemberBenefitLogDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(MemberBenefitLogDO::getId));
    }
}

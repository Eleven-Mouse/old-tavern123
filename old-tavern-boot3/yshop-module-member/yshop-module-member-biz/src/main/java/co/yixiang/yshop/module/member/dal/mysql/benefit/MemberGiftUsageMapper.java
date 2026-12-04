package co.yixiang.yshop.module.member.dal.mysql.benefit;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.framework.mybatis.core.query.LambdaQueryWrapperX;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftUsageDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface MemberGiftUsageMapper extends BaseMapperX<MemberGiftUsageDO> {
    default List<MemberGiftUsageDO> selectForOrder(Long memberId, Long orderId) {
        return selectList(new LambdaQueryWrapperX<MemberGiftUsageDO>()
                .eq(MemberGiftUsageDO::getMemberId, memberId).eq(MemberGiftUsageDO::getOrderId, orderId));
    }
}

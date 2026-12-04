package co.yixiang.yshop.module.member.dal.mysql.benefit;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberExpirySubscriptionDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MemberExpirySubscriptionMapper extends BaseMapperX<MemberExpirySubscriptionDO> {
    default MemberExpirySubscriptionDO findByMemberId(Long memberId) {
        return selectOne(MemberExpirySubscriptionDO::getMemberId, memberId);
    }

    default int consumeWechat(Long memberId, String templateId) {
        return update(null, new LambdaUpdateWrapper<MemberExpirySubscriptionDO>()
                .eq(MemberExpirySubscriptionDO::getMemberId, memberId)
                .eq(MemberExpirySubscriptionDO::getWechatTemplateId, templateId)
                .eq(MemberExpirySubscriptionDO::getWechatReady, true)
                .set(MemberExpirySubscriptionDO::getWechatReady, false));
    }
}

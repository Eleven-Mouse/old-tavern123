package co.yixiang.yshop.module.member.dal.mysql.benefit;

import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.framework.mybatis.core.query.LambdaQueryWrapperX;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberGiftPageReqVO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.List;

@Mapper
public interface MemberGiftMapper extends BaseMapperX<MemberGiftDO> {
    default List<MemberGiftDO> selectForReturn(Long memberId, List<Long> giftIds) {
        if (giftIds.isEmpty()) return List.of();
        return selectList(new LambdaQueryWrapperX<MemberGiftDO>()
                .eq(MemberGiftDO::getMemberId, memberId).in(MemberGiftDO::getId, giftIds)
                .orderByAsc(MemberGiftDO::getExpireTime).orderByAsc(MemberGiftDO::getId).last("FOR UPDATE"));
    }
    default PageResult<MemberGiftDO> selectPage(MemberGiftPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<MemberGiftDO>()
                .eqIfPresent(MemberGiftDO::getMemberId, reqVO.getMemberId())
                .eqIfPresent(MemberGiftDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(MemberGiftDO::getExpireTime, reqVO.getExpireTime())
                .orderByAsc(MemberGiftDO::getExpireTime));
    }
    default List<MemberGiftDO> selectActiveByMemberId(Long memberId) {
        return selectList(new LambdaQueryWrapperX<MemberGiftDO>()
                .eq(MemberGiftDO::getMemberId, memberId)
                .eq(MemberGiftDO::getStatus, 0)
                .gt(MemberGiftDO::getRemainAmount, 0)
                .and(w -> w.isNull(MemberGiftDO::getExpireTime).or().gt(MemberGiftDO::getExpireTime, LocalDateTime.now()))
                .last("ORDER BY expire_time IS NULL, expire_time, id"));
    }
    default List<MemberGiftDO> selectActiveForUpdate(Long memberId) {
        return selectList(new LambdaQueryWrapperX<MemberGiftDO>()
                .eq(MemberGiftDO::getMemberId, memberId)
                .eq(MemberGiftDO::getStatus, 0)
                .gt(MemberGiftDO::getRemainAmount, 0)
                .and(w -> w.isNull(MemberGiftDO::getExpireTime).or().gt(MemberGiftDO::getExpireTime, LocalDateTime.now()))
                .last("ORDER BY expire_time IS NULL, expire_time, id FOR UPDATE"));
    }
    default MemberGiftDO selectAutoGift(Long memberId, Long benefitConfigId, LocalDate grantDate) {
        return selectOne(new LambdaQueryWrapperX<MemberGiftDO>()
                .eq(MemberGiftDO::getMemberId, memberId)
                .eq(MemberGiftDO::getBenefitConfigId, benefitConfigId)
                .eq(MemberGiftDO::getGrantDate, grantDate));
    }
    default List<MemberGiftDO> selectExpiring(LocalDateTime start, LocalDateTime end) {
        return selectList(new LambdaQueryWrapperX<MemberGiftDO>()
                .eq(MemberGiftDO::getStatus, 0)
                .gt(MemberGiftDO::getRemainAmount, 0)
                .between(MemberGiftDO::getExpireTime, start, end)
                .orderByAsc(MemberGiftDO::getExpireTime));
    }
    default int expireDueGifts() {
        return update(null, new LambdaUpdateWrapper<MemberGiftDO>()
                .eq(MemberGiftDO::getStatus, 0)
                .lt(MemberGiftDO::getExpireTime, LocalDateTime.now())
                .set(MemberGiftDO::getStatus, 2));
    }
    default List<MemberGiftDO> selectExpiryReminders(LocalDateTime start, LocalDateTime end) {
        return selectList(new LambdaQueryWrapperX<MemberGiftDO>()
                .eq(MemberGiftDO::getStatus, 0)
                .gt(MemberGiftDO::getRemainAmount, 0)
                .ge(MemberGiftDO::getExpireTime, start)
                .lt(MemberGiftDO::getExpireTime, end)
                .orderByAsc(MemberGiftDO::getExpireTime));
    }
    default int advanceReminder(Long id, int reminder, LocalDateTime now) {
        return update(null, new LambdaUpdateWrapper<MemberGiftDO>()
                .eq(MemberGiftDO::getId, id)
                .eq(MemberGiftDO::getStatus, 0)
                .gt(MemberGiftDO::getRemainAmount, 0)
                .gt(MemberGiftDO::getExpireTime, now)
                .lt(MemberGiftDO::getReminded, reminder)
                .set(MemberGiftDO::getReminded, reminder));
    }
}

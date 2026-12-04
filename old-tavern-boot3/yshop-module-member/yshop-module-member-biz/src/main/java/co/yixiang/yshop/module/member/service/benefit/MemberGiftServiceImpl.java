package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberGiftCreateReqVO;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberGiftPageReqVO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberTagMapper;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberTagDO;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberTagSetReqVO;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.infra.api.websocket.WebSocketSenderApi;
import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.module.member.service.benefit.dto.MemberGiftExpiryReminderDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import java.util.List;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

@Service @Validated
public class MemberGiftServiceImpl implements MemberGiftService {
    @Resource private MemberGiftMapper memberGiftMapper;
    @Resource private MemberTagMapper memberTagMapper;
    @Resource private MemberUserMapper memberUserMapper;
    @Resource private WebSocketSenderApi webSocketSenderApi;
    @Override @Transactional(rollbackFor = Exception.class) public Long createGift(MemberGiftCreateReqVO reqVO) {
        if (memberUserMapper.selectById(reqVO.getMemberId()) == null) {
            throw co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception(
                    co.yixiang.yshop.module.member.enums.ErrorCodeConstants.USER_NOT_EXISTS);
        }
        MemberGiftDO gift = new MemberGiftDO();
        gift.setRequestId(reqVO.getRequestId());
        gift.setMemberId(reqVO.getMemberId()); gift.setSource(reqVO.getSource());
        gift.setAmount(reqVO.getAmount()); gift.setRemainAmount(reqVO.getAmount());
        gift.setReason(reqVO.getReason()); gift.setExpireTime(reqVO.getExpireTime().withNano(0));
        gift.setStatus(0); gift.setReminded(0);
        try {
            memberGiftMapper.insert(gift);
        } catch (org.springframework.dao.DuplicateKeyException error) {
            if (reqVO.getRequestId() == null) throw error;
            // 先由唯一索引领取发放请求，再更新会员汇总，与抵扣保持明细到会员的锁顺序。
            var previous = memberGiftMapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MemberGiftDO>()
                    .eq(MemberGiftDO::getRequestId, reqVO.getRequestId()).last("FOR UPDATE"));
            if (previous == null) throw error;
            if (!reqVO.getMemberId().equals(previous.getMemberId()) || reqVO.getAmount().compareTo(previous.getAmount()) != 0
                    || !java.util.Objects.equals(reqVO.getSource(), previous.getSource())
                    || !java.util.Objects.equals(reqVO.getReason(), previous.getReason())
                    || !java.util.Objects.equals(reqVO.getExpireTime().withNano(0), previous.getExpireTime())) {
                throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "请求编号已用于其他赠送，请核对原登记记录");
            }
            return previous.getId();
        }
        if (memberUserMapper.incGiftRemain(reqVO.getMemberId(), reqVO.getAmount()) != 1) throw new IllegalStateException("会员权益汇总更新失败");
        return gift.getId();
    }
    @Override public PageResult<MemberGiftDO> getGiftPage(MemberGiftPageReqVO reqVO) { return memberGiftMapper.selectPage(reqVO); }
    @Override public List<MemberTagDO> getTags(Long memberId) { return memberTagMapper.selectListByMemberId(memberId); }
    @Override public void setTags(MemberTagSetReqVO reqVO) {
        throw new co.yixiang.yshop.framework.common.exception.ServiceException(409, "标签已改为预设多选，请刷新后台后通过会员标签入口保存");
    }
    @Override public List<MemberGiftDO> getExpiringGifts(java.time.LocalDateTime start, java.time.LocalDateTime end) { return memberGiftMapper.selectExpiring(start, end); }
    @Override @Transactional(rollbackFor = Exception.class)
    public int expireDueGifts() {
        var expired = memberGiftMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MemberGiftDO>()
                .eq(MemberGiftDO::getStatus, 0).le(MemberGiftDO::getExpireTime, LocalDateTime.now())
                .orderByAsc(MemberGiftDO::getExpireTime).orderByAsc(MemberGiftDO::getId).last("FOR UPDATE"));
        for (var gift : expired) {
            gift.setStatus(2);
            if (memberGiftMapper.updateById(gift) != 1) throw new IllegalStateException("权益到期更新失败");
            if (gift.getRemainAmount().signum() > 0 && memberUserMapper.decGiftRemain(gift.getMemberId(), gift.getRemainAmount()) != 1) {
                throw new IllegalStateException("权益到期汇总更新失败");
            }
        }
        return expired.size();
    }
    @Override public List<MemberGiftExpiryReminderDTO> getExpiryReminders(Integer days) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = days == null || days == 0 ? now : now.toLocalDate().plusDays(days).atStartOfDay();
        LocalDateTime end = now.toLocalDate().plusDays(days == null ? 8 : days + 1).atStartOfDay();
        return memberGiftMapper.selectExpiryReminders(start, end).stream().map(gift -> new MemberGiftExpiryReminderDTO(
                gift.getId(), gift.getMemberId(), gift.getAmount(), gift.getRemainAmount(), gift.getReason(), gift.getExpireTime(),
                ChronoUnit.DAYS.between(now.toLocalDate(), gift.getExpireTime().toLocalDate()))).toList();
    }
    @Override public int markExpiringGifts() {
        int updated = 0;
        LocalDateTime now = LocalDateTime.now();
        for (int days : new int[] { 7, 3, 1, 0 }) {
            int reminder = days == 7 ? 1 : days == 3 ? 2 : days == 1 ? 3 : 4;
            LocalDateTime start = days == 0 ? now : now.toLocalDate().plusDays(days).atStartOfDay();
            LocalDateTime end = now.toLocalDate().plusDays(days + 1).atStartOfDay();
            for (MemberGiftDO gift : memberGiftMapper.selectExpiryReminders(start, end)) {
                if (memberGiftMapper.advanceReminder(gift.getId(), reminder, now) > 0) {
                    updated++;
                    webSocketSenderApi.sendObject(UserTypeEnum.ADMIN.getValue(), "gift-expire", java.util.Map.of(
                            "memberId", gift.getMemberId(), "amount", gift.getRemainAmount(), "expireTime", gift.getExpireTime(), "days", days));
                }
            }
        }
        return updated;
    }
}

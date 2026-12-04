package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.module.member.controller.app.benefit.MemberExpirySubscriptionReqVO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberExpirySubscriptionDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberExpirySubscriptionMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import java.util.Objects;

import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.member.enums.ErrorCodeConstants.*;

@Service
public class MemberExpirySubscriptionService {
    @Resource private MemberExpirySubscriptionMapper subscriptionMapper;
    @Resource private MemberUserMapper memberUserMapper;
    @Resource private MemberExpiryNoticeProperties properties;

    public record Preferences(boolean smsAvailable, boolean wechatAvailable, String templateId,
                              boolean mobileBound, boolean smsEnabled, boolean wechatReady) {}

    public Preferences get(Long memberId) {
        var member = memberUserMapper.selectById(memberId);
        if (member == null) throw exception(USER_NOT_EXISTS);
        var subscription = subscriptionMapper.findByMemberId(memberId);
        return new Preferences(properties.isSmsEnabled(), properties.isWechatEnabled(),
                properties.isWechatEnabled() ? properties.getWechatTemplateId() : "",
                StringUtils.hasText(member.getMobile()), subscription != null && Boolean.TRUE.equals(subscription.getSmsEnabled()),
                subscription != null && Boolean.TRUE.equals(subscription.getWechatReady())
                        && Objects.equals(subscription.getWechatTemplateId(), properties.getWechatTemplateId()));
    }

    public void save(Long memberId, MemberExpirySubscriptionReqVO request) {
        var preferences = get(memberId);
        if (Boolean.TRUE.equals(request.getSmsEnabled()) && (!preferences.smsAvailable() || !preferences.mobileBound())) {
            throw exception(MEMBER_EXPIRY_SMS_UNAVAILABLE);
        }
        if (Boolean.TRUE.equals(request.getWechatAccepted()) && (!preferences.wechatAvailable()
                || !Objects.equals(preferences.templateId(), request.getTemplateId()))) {
            throw exception(MEMBER_EXPIRY_WECHAT_UNAVAILABLE);
        }
        var subscription = subscriptionMapper.findByMemberId(memberId);
        if (subscription == null) {
            subscription = new MemberExpirySubscriptionDO().setMemberId(memberId).setSmsEnabled(false).setWechatReady(false);
            try { subscriptionMapper.insert(subscription); }
            catch (DuplicateKeyException ex) { subscription = subscriptionMapper.findByMemberId(memberId); }
        }
        var update = new MemberExpirySubscriptionDO().setId(subscription.getId());
        update.setSmsEnabled(request.getSmsEnabled());
        if (request.getWechatAccepted() != null) {
            update.setWechatReady(request.getWechatAccepted());
            if (request.getWechatAccepted()) update.setWechatTemplateId(request.getTemplateId());
        }
        subscriptionMapper.updateById(update);
    }
}

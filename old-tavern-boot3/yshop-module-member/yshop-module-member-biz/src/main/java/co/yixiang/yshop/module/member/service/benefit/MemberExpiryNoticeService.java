package co.yixiang.yshop.module.member.service.benefit;

import cn.binarywang.wx.miniapp.api.WxMaService;
import cn.binarywang.wx.miniapp.bean.WxMaSubscribeMessage;
import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import co.yixiang.yshop.module.infra.api.websocket.WebSocketSenderApi;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberExpiryNoticeDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberExpiryNoticeMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberExpirySubscriptionMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.member.service.benefit.dto.MemberGiftExpiryReminderDTO;
import co.yixiang.yshop.module.system.api.sms.SmsSendApi;
import co.yixiang.yshop.module.system.api.sms.dto.send.SmsSendSingleToUserReqDTO;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.format.DateTimeFormatter;
import java.util.Map;

/** 外部通知单独领取发送记录；渠道结果不影响权益的可用状态。 */
@Service
public class MemberExpiryNoticeService {
    @Resource private MemberGiftService giftService;
    @Resource private MemberCouponExpiryService couponService;
    @Resource(name = "memberExpiryNoticeMapper") private MemberExpiryNoticeMapper noticeMapper;
    @Resource private MemberExpirySubscriptionMapper subscriptionMapper;
    @Resource private MemberUserMapper memberUserMapper;
    @Resource private MemberExpiryNoticeProperties properties;
    @Resource private SmsSendApi smsSendApi;
    @Resource private WxMaService wxMaService;
    @Resource private WebSocketSenderApi webSocketSenderApi;
    @Resource private MemberOperationService operations;

    public record ChannelStatus(boolean smsEnabled, boolean wechatEnabled) {}

    public ChannelStatus getChannelStatus() { return new ChannelStatus(properties.isSmsEnabled(), properties.isWechatEnabled()); }

    public PageResult<MemberExpiryNoticeDO> getPage(PageParam page) {
        return noticeMapper.selectPage(page, new LambdaQueryWrapper<MemberExpiryNoticeDO>().orderByDesc(MemberExpiryNoticeDO::getId));
    }

    public int remind() {
        int submitted = 0;
        // 单次微信授权优先用于更临近到期的权益。
        for (int days : new int[] { 0, 3, 7 }) {
            for (var reminder : operations.reminders(days)) {
                submitted += notifyMember(reminder.kind(), reminder.benefit());
                submitted += send(reminder.kind(), reminder.benefit(), "STAFF", () -> {
                    webSocketSenderApi.sendObject(UserTypeEnum.ADMIN.getValue(), "member-expire", Map.of("memberId", reminder.benefit().memberId(), "reason", reminder.benefit().reason(), "days", days));
                    return null;
                });
            }
            for (var gift : giftService.getExpiryReminders(days)) submitted += notifyMember("GIFT", gift);
            for (var coupon : couponService.getReminders(days, null)) {
                submitted += send("COUPON", coupon, "STAFF", () -> {
                    webSocketSenderApi.sendObject(UserTypeEnum.ADMIN.getValue(), "coupon-expire", Map.of(
                            "memberId", coupon.memberId(), "amount", coupon.remainAmount(), "expireTime", coupon.expireTime(), "days", days));
                    return null;
                });
                submitted += notifyMember("COUPON", coupon);
            }
        }
        return submitted;
    }

    int notifyMember(String kind, MemberGiftExpiryReminderDTO benefit) {
        var subscription = subscriptionMapper.findByMemberId(benefit.memberId());
        if (subscription == null) return 0;
        var member = memberUserMapper.selectById(benefit.memberId());
        if (member == null) return 0;
        int submitted = 0;
        String name = StringUtils.hasText(benefit.reason()) ? benefit.reason() : "会员权益";
        String expiry = benefit.expireTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        if (properties.isSmsEnabled() && Boolean.TRUE.equals(subscription.getSmsEnabled()) && StringUtils.hasText(member.getMobile())) {
            submitted += send(kind, benefit, "SMS", () -> {
                Long logId = smsSendApi.sendSingleSmsToMember(new SmsSendSingleToUserReqDTO().setUserId(member.getId())
                        .setMobile(member.getMobile()).setTemplateCode(properties.getSmsTemplateCode()).setTemplateParams(Map.of(
                                "name", name, "expireTime", expiry, "days", benefit.days(), "amount", benefit.remainAmount())));
                if (logId == null) throw new IllegalStateException("短信服务未返回日志编号");
                return logId;
            });
        }
        if (properties.isWechatEnabled() && Boolean.TRUE.equals(subscription.getWechatReady())
                && properties.getWechatTemplateId().equals(subscription.getWechatTemplateId())
                && StringUtils.hasText(member.getRoutineOpenid())) {
            submitted += send(kind, benefit, "WECHAT", () -> {
                if (subscriptionMapper.consumeWechat(member.getId(), properties.getWechatTemplateId()) == 0) return -1L;
                var message = WxMaSubscribeMessage.builder().toUser(member.getRoutineOpenid())
                        .templateId(properties.getWechatTemplateId()).page("pages/mine/mine").build();
                message.addData(new WxMaSubscribeMessage.MsgData(properties.getWechatNameField(),
                        name.substring(0, name.offsetByCodePoints(0, Math.min(name.codePointCount(0, name.length()), 20)))));
                message.addData(new WxMaSubscribeMessage.MsgData(properties.getWechatExpiryField(), expiry));
                wxMaService.getMsgService().sendSubscribeMsg(message);
                return null;
            });
        }
        return submitted;
    }

    private int send(String kind, MemberGiftExpiryReminderDTO benefit, String channel, Sender sender) {
        var notice = new MemberExpiryNoticeDO().setKind(kind).setBenefitId(benefit.id()).setMemberId(benefit.memberId())
                .setExpireTime(benefit.expireTime()).setReminderDays((int) benefit.days()).setChannel(channel).setStatus(0);
        try { noticeMapper.insert(notice); }
        catch (DuplicateKeyException ex) { return 0; }
        try {
            Long channelLogId = sender.send();
            notice.setStatus(Long.valueOf(-1).equals(channelLogId) ? 3 : 1);
            if (channelLogId != null && channelLogId >= 0) notice.setChannelLogId(channelLogId);
        } catch (Exception ex) {
            notice.setStatus(2);
            // 错误类型足以排查渠道日志，不保存可能包含手机号或 openid 的异常正文。
            notice.setErrorCode(ex.getClass().getSimpleName());
        }
        noticeMapper.updateById(notice);
        return notice.getStatus() == 1 ? 1 : 0;
    }

    @FunctionalInterface
    private interface Sender { Long send() throws Exception; }
}

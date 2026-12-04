package co.yixiang.yshop.module.member.service.user;

import cn.binarywang.wx.miniapp.api.WxMaService;
import cn.hutool.core.util.StrUtil;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.member.controller.app.user.vo.*;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.system.api.sms.SmsCodeApi;
import co.yixiang.yshop.module.system.api.sms.dto.code.SmsCodeUseReqDTO;
import co.yixiang.yshop.module.system.enums.sms.SmsSceneEnum;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import static co.yixiang.yshop.framework.common.util.servlet.ServletUtils.getClientIP;

@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class MemberProfileService {
    private final MemberUserMapper users;
    private final SmsCodeApi sms;
    private final WxMaService wx;

    public void update(Long memberId, AppMemberProfileReqVO req) {
        lockEnabled(memberId);
        var update = new MemberUserDO(); update.setId(memberId);
        // 空值不覆盖已有资料，生日只能由会员主动填写。
        if (StrUtil.isNotBlank(req.getNickname())) update.setNickname(req.getNickname().trim());
        if (StrUtil.isNotBlank(req.getAvatar())) {
            if (!req.getAvatar().matches("https?://[^\\s]+")) throw invalid("头像地址无效");
            update.setAvatar(req.getAvatar());
        }
        if (StrUtil.isNotBlank(req.getBirthday())) {
            try {
                LocalDate date = LocalDate.parse(req.getBirthday());
                if (date.isAfter(LocalDate.now()) || !date.toString().equals(req.getBirthday())) throw invalid("生日无效");
            } catch (DateTimeParseException error) { throw invalid("生日格式应为 YYYY-MM-DD"); }
            update.setBirthday(req.getBirthday());
        }
        if (req.getGender() != null) {
            if (req.getGender() != 0 && req.getGender() != 1) throw invalid("性别无效");
            update.setGender(req.getGender());
        }
        if (update.getNickname() != null || update.getAvatar() != null || update.getBirthday() != null || update.getGender() != null) users.updateById(update);
    }

    public void bindMobile(Long memberId, AppMemberBindMobileReqVO req) {
        var current = lockEnabled(memberId);
        if (StrUtil.isNotBlank(current.getMobile()) && !Objects.equals(current.getMobile(), req.getMobile())) throw invalid("已有手机号，请联系门店核对换绑");
        sms.useSmsCode(new SmsCodeUseReqDTO().setMobile(req.getMobile()).setCode(req.getCode())
                .setScene(SmsSceneEnum.MEMBER_UPDATE_MOBILE.getScene()).setUsedIp(getClientIP()));
        var owner = users.selectByMobile(req.getMobile());
        if (owner != null && !memberId.equals(owner.getId())) throw invalid("手机号已属于其他会员，请使用短信登录原会员或联系门店核对，不自动合并");
        try { users.updateById(MemberUserDO.builder().id(memberId).mobile(req.getMobile()).build()); }
        catch (DuplicateKeyException error) { throw invalid("手机号已绑定，请刷新后核对"); }
    }

    public void bindWechat(Long memberId, String code) {
        String openid;
        try { openid = wx.getUserService().getSessionInfo(code).getOpenid(); }
        catch (Exception error) { throw invalid("微信身份验证失败，请重试"); }
        if (StrUtil.isBlank(openid)) throw invalid("微信身份验证失败，请重试");
        var current = lockEnabled(memberId);
        if (StrUtil.isNotBlank(current.getRoutineOpenid()) && !openid.equals(current.getRoutineOpenid())) throw invalid("当前会员已绑定其他微信，请联系门店核对");
        var owner = users.selectOne(new LambdaQueryWrapper<MemberUserDO>().eq(MemberUserDO::getRoutineOpenid, openid));
        if (owner != null && !memberId.equals(owner.getId())) throw invalid("微信已属于其他会员，请恢复原会员身份或联系门店核对，不自动合并");
        try { users.updateById(MemberUserDO.builder().id(memberId).routineOpenid(openid).build()); }
        catch (DuplicateKeyException error) { throw invalid("微信身份已绑定，请刷新后核对"); }
    }

    private MemberUserDO lockEnabled(Long memberId) {
        var user = users.selectOne(new LambdaQueryWrapper<MemberUserDO>().eq(MemberUserDO::getId, memberId).last("FOR UPDATE"));
        if (user == null || !Integer.valueOf(0).equals(user.getStatus())) throw invalid("会员不存在或已停用");
        return user;
    }
    private ServiceException invalid(String text) { return new ServiceException(409, text); }
}

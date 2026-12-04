package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.framework.quartz.core.handler.JobHandler;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

@Component("memberBirthdayGiftJob")
public class MemberBirthdayGiftJob implements JobHandler {
    @Resource private MemberBirthdayGiftService memberBirthdayGiftService;

    @Override
    public String execute(String param) {
        return "已发放生日礼 " + memberBirthdayGiftService.grantToday() + " 份";
    }
}

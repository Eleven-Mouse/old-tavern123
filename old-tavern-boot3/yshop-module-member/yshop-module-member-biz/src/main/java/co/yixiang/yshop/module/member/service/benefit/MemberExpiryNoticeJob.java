package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.framework.quartz.core.handler.JobHandler;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

@Component("memberExpiryNoticeJob")
public class MemberExpiryNoticeJob implements JobHandler {
    @Resource private MemberExpiryNoticeService noticeService;

    @Override public String execute(String param) {
        return "已提交到期通知（含员工优惠券提示） " + noticeService.remind() + " 条";
    }
}

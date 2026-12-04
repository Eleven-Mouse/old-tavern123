package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.framework.quartz.core.handler.JobHandler;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/** 在任务中心配置为每日执行；可安全重试。 */
@Component("memberGiftExpireJob")
public class MemberGiftExpireJob implements JobHandler {
    @Resource private MemberGiftService memberGiftService;
    @Override public String execute(String param) {
        int expired = memberGiftService.expireDueGifts();
        int reminded = memberGiftService.markExpiringGifts();
        return "已过期 " + expired + " 条，标记即将到期会员权益 " + reminded + " 条";
    }
}

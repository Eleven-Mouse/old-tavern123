package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.framework.quartz.core.handler.JobHandler;
import org.springframework.stereotype.Component;

/** 保留旧任务名称，防止旧调度覆盖人工授予的等级。 */
@Component("memberLevelJob")
public class MemberLevelJob implements JobHandler {
    @Override
    public String execute(String param) {
        return "已停用消费自动重算，会员等级仅由店长或管理员人工授予";
    }
}

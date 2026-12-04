package co.yixiang.yshop.module.member.controller.app.benefit;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class MemberExpirySubscriptionReqVO {
    private Boolean smsEnabled;
    private Boolean wechatAccepted;
    @Size(max = 128) private String templateId;

    @AssertTrue(message = "请选择需要变更的通知方式")
    public boolean isActionPresent() { return smsEnabled != null || wechatAccepted != null; }
}

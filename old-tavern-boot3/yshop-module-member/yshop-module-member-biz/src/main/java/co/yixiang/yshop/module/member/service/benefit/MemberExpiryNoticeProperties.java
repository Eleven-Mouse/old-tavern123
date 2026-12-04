package co.yixiang.yshop.module.member.service.benefit;

import jakarta.validation.constraints.AssertTrue;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;
import org.springframework.util.StringUtils;

@Component
@ConfigurationProperties(prefix = "yshop.member-expiry-notice")
@Validated
@Data
public class MemberExpiryNoticeProperties {
    private boolean smsEnabled;
    private String smsTemplateCode = "";
    private boolean wechatEnabled;
    private String wechatTemplateId = "";
    private String wechatNameField = "thing1";
    private String wechatExpiryField = "time2";

    @AssertTrue(message = "启用到期短信前必须配置短信模板编号")
    public boolean isSmsConfigValid() { return !smsEnabled || StringUtils.hasText(smsTemplateCode); }

    @AssertTrue(message = "启用到期订阅消息前必须配置模板ID及不同的名称、到期时间字段")
    public boolean isWechatConfigValid() {
        return !wechatEnabled || (StringUtils.hasText(wechatTemplateId)
                && wechatNameField.matches("thing[0-9]+") && wechatExpiryField.matches("time[0-9]+")
                && !wechatNameField.equals(wechatExpiryField));
    }
}

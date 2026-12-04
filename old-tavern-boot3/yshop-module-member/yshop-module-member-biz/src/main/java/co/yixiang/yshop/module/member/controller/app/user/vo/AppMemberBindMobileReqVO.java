package co.yixiang.yshop.module.member.controller.app.user.vo;

import co.yixiang.yshop.framework.common.validation.Mobile;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class AppMemberBindMobileReqVO {
    @NotBlank @Mobile private String mobile;
    @NotBlank @Pattern(regexp = "[0-9]{6}") private String code;
}

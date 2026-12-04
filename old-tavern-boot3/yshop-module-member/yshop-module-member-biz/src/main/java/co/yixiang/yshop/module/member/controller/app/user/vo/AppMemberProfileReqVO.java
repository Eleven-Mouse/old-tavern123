package co.yixiang.yshop.module.member.controller.app.user.vo;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AppMemberProfileReqVO {
    @Size(max = 30) private String nickname;
    @Size(max = 256) private String avatar;
    private String birthday;
    private Integer gender;
}

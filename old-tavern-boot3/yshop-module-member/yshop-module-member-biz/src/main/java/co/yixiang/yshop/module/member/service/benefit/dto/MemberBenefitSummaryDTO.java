package co.yixiang.yshop.module.member.service.benefit.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 会员权益展示快照，不包含充值或余额信息。 */
@Data
public class MemberBenefitSummaryDTO {
    private Long memberId;
    private String memberCode;
    private String nickname;
    private String levelName;
    private BigDecimal discount;
    private BigDecimal giftRemain;
    private List<String> tags;
    private List<Gift> expiringGifts;
    private List<Gift> birthdayGifts;
    private List<Benefit> benefits;

    @Data public static class Gift { private BigDecimal remainAmount; private LocalDateTime expireTime; private String reason; }
    @Data public static class Benefit { private Integer type; private String name; private String content; }
}

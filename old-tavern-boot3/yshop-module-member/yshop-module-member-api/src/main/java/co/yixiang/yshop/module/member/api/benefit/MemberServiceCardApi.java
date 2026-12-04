package co.yixiang.yshop.module.member.api.benefit;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** 仅供已鉴权的员工服务场景，不向同桌其他顾客公开内部标签。 */
public interface MemberServiceCardApi {
    Map<Long, Card> cards(List<Long> memberIds);
    record Card(String levelName, BigDecimal discount, LocalDateTime expireTime, List<String> tags) {}
}

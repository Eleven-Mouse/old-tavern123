package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class MemberGiftQueryApiImpl implements MemberGiftQueryApi {
    private final MemberGiftMapper gifts;

    public BigDecimal availableAmount(Long memberId) {
        if (memberId == null || memberId <= 0) return BigDecimal.ZERO;
        return gifts.selectActiveByMemberId(memberId).stream()
                .map(gift -> gift.getRemainAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}

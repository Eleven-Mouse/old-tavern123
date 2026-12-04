package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.module.coupon.api.expiry.CouponExpiryApi;
import co.yixiang.yshop.module.member.dal.dataobject.operation.MemberDrinkGrantDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.mysql.operation.MemberDrinkGrantMapper;
import co.yixiang.yshop.module.member.dal.mysql.operation.MemberQualificationMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.member.enums.ErrorCodeConstants.USER_NOT_EXISTS;

@Service
public class MemberExpiryOverviewService {
    @Resource private MemberUserMapper users;
    @Resource private MemberGiftMapper gifts;
    @Resource private MemberDrinkGrantMapper drinks;
    @Resource private MemberQualificationMapper qualifications;
    @Resource private CouponExpiryApi coupons;
    @Resource private MemberPointService points;

    public record Item(String key, String name, BigDecimal value, String unit, LocalDateTime expireTime) {}
    public record Overview(long points, long pendingPoints, List<Item> items) {}

    public Overview get(Long memberId) {
        var member = users.selectById(memberId);
        if (member == null) throw exception(USER_NOT_EXISTS);
        LocalDateTime now = LocalDateTime.now();
        List<Item> items = new ArrayList<>();
        var pointOverview = points.overview(member);
        for (var lot : pointOverview.lots()) {
            if (lot.getExpireTime() != null && lot.getExpireTime().isAfter(now)) {
                items.add(new Item("points-" + lot.getId(), lot.getReason(), BigDecimal.valueOf(lot.getRemaining()), "积分", lot.getExpireTime()));
            }
        }
        for (var gift : gifts.selectActiveByMemberId(memberId)) {
            items.add(new Item("gift-" + gift.getId(), gift.getReason() == null ? "促销权益" : gift.getReason(),
                    gift.getRemainAmount(), "元", gift.getExpireTime()));
        }
        for (var drink : drinks.selectList(new LambdaQueryWrapper<MemberDrinkGrantDO>()
                .eq(MemberDrinkGrantDO::getMemberId, memberId).gt(MemberDrinkGrantDO::getRemaining, 0)
                .gt(MemberDrinkGrantDO::getExpireTime, now))) {
            items.add(new Item("drink-" + drink.getId(), drink.getName(),
                    BigDecimal.valueOf(drink.getRemaining()), "杯", drink.getExpireTime()));
        }
        var qualification = qualifications.selectById(memberId);
        if (qualification != null && qualification.getExpireTime() != null && qualification.getDiscount() != null) {
            items.add(new Item("qualification", qualification.getLevelName(),
                    qualification.getDiscount().multiply(BigDecimal.TEN), "折", qualification.getExpireTime()));
        }
        for (var coupon : coupons.findExpiring(now, LocalDateTime.of(9999, 12, 31, 23, 59, 59), memberId)) {
            items.add(new Item("coupon-" + coupon.id(), coupon.title(), coupon.value(), "元优惠券", coupon.expireTime()));
        }
        var sorted = items.stream().filter(item -> item.expireTime() != null && item.expireTime().isAfter(now))
                .sorted(Comparator.comparing(Item::expireTime).thenComparing(Item::key)).toList();
        return new Overview(pointOverview.available(), pointOverview.pending(), sorted);
    }
}

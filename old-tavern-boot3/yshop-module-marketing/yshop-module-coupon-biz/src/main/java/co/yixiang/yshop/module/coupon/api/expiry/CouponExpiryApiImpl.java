package co.yixiang.yshop.module.coupon.api.expiry;

import co.yixiang.yshop.module.coupon.dal.dataobject.couponuser.CouponUserDO;
import co.yixiang.yshop.module.coupon.dal.mysql.couponuser.CouponUserMapper;
import co.yixiang.yshop.framework.mybatis.core.query.LambdaQueryWrapperX;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class CouponExpiryApiImpl implements CouponExpiryApi {
    @Resource private CouponUserMapper couponUserMapper;

    @Override
    public List<ExpiringCoupon> findExpiring(LocalDateTime start, LocalDateTime end, Long memberId) {
        return couponUserMapper.selectList(new LambdaQueryWrapperX<CouponUserDO>()
                .eq(CouponUserDO::getStatus, 0)
                .eqIfPresent(CouponUserDO::getUserId, memberId)
                .gt(CouponUserDO::getUserId, 0)
                .ge(CouponUserDO::getEndTime, start)
                .lt(CouponUserDO::getEndTime, end)
                .orderByAsc(CouponUserDO::getEndTime)).stream().map(coupon -> new ExpiringCoupon(
                        coupon.getId().longValue(), coupon.getUserId().longValue(), coupon.getTitle(),
                        coupon.getValue(), coupon.getEndTime())).toList();
    }
}

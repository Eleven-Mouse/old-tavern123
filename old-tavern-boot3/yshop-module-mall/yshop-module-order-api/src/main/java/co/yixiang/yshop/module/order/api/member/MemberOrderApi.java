package co.yixiang.yshop.module.order.api.member;

import java.math.BigDecimal;

/** 供会员模块计算等级使用的订单聚合接口。 */
public interface MemberOrderApi {

    /** 返回会员已支付且未退款订单的累计实付金额。 */
    BigDecimal getPaidAmount(Long memberId);

}

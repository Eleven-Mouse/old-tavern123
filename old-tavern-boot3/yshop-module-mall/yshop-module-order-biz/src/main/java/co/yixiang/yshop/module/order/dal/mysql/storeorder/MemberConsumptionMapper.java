package co.yixiang.yshop.module.order.dal.mysql.storeorder;

import co.yixiang.yshop.module.order.api.member.MemberConsumptionDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;

/** 独立只读投影，不改变现有下单、付款或历史账单接口。 */
@Mapper
public interface MemberConsumptionMapper {
    String FILTER = """
        FROM yshop_store_order o
        WHERE (o.uid = #{memberId} AND o.uid > 0 OR o.dine_model=2 AND EXISTS
          (SELECT 1 FROM yshop_dine_order_batch b WHERE b.order_id=o.id AND b.member_id=#{memberId})) AND o.dine_type = 1
          AND o.paid = 1 AND o.order_state = 70 AND o.deleted = 0
          AND o.pay_type IN ('offline', 'weixin', 'alipay')
        """;

    @Select("SELECT COUNT(*) " + FILTER)
    long count(@Param("memberId") Long memberId);

    @Select("""
        SELECT o.id AS orderId, o.order_id AS orderNo, o.shop_name AS shopName, o.table_code AS tableCode,
               COALESCE(o.pay_offline_time, o.pay_time) AS consumedAt,
               CASE WHEN o.dine_model=2 THEN (SELECT COALESCE(SUM(b.payable_amount),0) FROM yshop_dine_order_batch b WHERE b.order_id=o.id AND b.member_id=#{memberId})
               ELSE COALESCE(o.payable_amount, o.pay_price, 0) END AS paidAmount,
               CASE WHEN o.dine_model=2 THEN '本人点单批次已结账金额' WHEN o.payable_amount IS NULL THEN '历史支付金额' ELSE '结账快照' END AS amountSource,
               COALESCE((SELECT SUM(i.number) FROM yshop_store_order_cart_info i
                         WHERE i.oid = o.id AND i.number > 0 AND (o.dine_model IS NULL OR o.dine_model<>2 OR EXISTS
                          (SELECT 1 FROM yshop_dine_order_batch b WHERE b.id=i.batch_id AND b.member_id=#{memberId}))), 0) AS cupCount,
               CASE WHEN o.dine_model=2 THEN (SELECT COALESCE(SUM(ROUND((SELECT COALESCE(SUM(i.price*i.number),0) FROM yshop_store_order_cart_info i WHERE i.batch_id=b.id)*(1-b.discount_rate),2)+b.manual_discount),0) FROM yshop_dine_order_batch b WHERE b.order_id=o.id AND b.member_id=#{memberId}) ELSE COALESCE(o.deduction_price,0) END AS discountAmount,
               CASE WHEN o.dine_model=2 THEN (SELECT COALESCE(SUM(b.gift_amount),0) FROM yshop_dine_order_batch b WHERE b.order_id=o.id AND b.member_id=#{memberId}) ELSE COALESCE(o.gift_amount,0) END AS promotionAmount,
               CASE WHEN o.dine_model=2 THEN (SELECT COALESCE(SUM(b.coupon_amount),0) FROM yshop_dine_order_batch b WHERE b.order_id=o.id AND b.member_id=#{memberId}) ELSE COALESCE(o.coupon_price,0) END AS couponAmount,
               COALESCE(o.voucher_amount,0) AS voucherAmount
        """ + FILTER + """
        ORDER BY COALESCE(o.pay_offline_time, o.pay_time) DESC, o.id DESC
        LIMIT #{limit} OFFSET #{offset}
        """)
    List<MemberConsumptionDTO> selectRows(@Param("memberId") Long memberId, @Param("limit") int limit, @Param("offset") long offset);
}

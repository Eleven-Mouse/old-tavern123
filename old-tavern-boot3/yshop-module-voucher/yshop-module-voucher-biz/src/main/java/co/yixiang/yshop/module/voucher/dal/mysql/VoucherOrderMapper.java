package co.yixiang.yshop.module.voucher.dal.mysql;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import java.math.BigDecimal;

/** 仅操作阶段 2 新增的堂食抵扣字段，避免依赖订单 biz 实现。 */
@Mapper
public interface VoucherOrderMapper {
    @Select("select shop_id from yshop_store_order where id=#{orderId} and deleted=0")
    Long selectShopId(@Param("orderId") Long orderId);
    @Select("select count(1) from yshop_store_order where id=#{orderId} and dine_type=1 and order_state between 10 and 60 and paid=0 and deleted=0 "
            + "and (pay_type is null or (pay_type not like 'online_pending_%' and pay_type != 'table_checkout_offline'))")
    int countUnsettledDineOrder(@Param("orderId") Long orderId);
    @Select("select greatest(total_price - coalesce(deduction_price,0) - coalesce(coupon_price,0) - coalesce(voucher_amount,0) - coalesce(gift_amount,0), 0) from yshop_store_order where id=#{orderId}")
    BigDecimal selectPayable(@Param("orderId") Long orderId);
    @Update("update yshop_store_order set voucher_amount=voucher_amount + #{amount} where id=#{orderId} and dine_type=1")
    int addVoucherAmount(@Param("orderId") Long orderId, @Param("amount") BigDecimal amount);
    @Update("update yshop_store_order set voucher_amount=greatest(voucher_amount - #{amount}, 0), state_version=state_version+1 "
            + "where id=#{orderId} and dine_type=1 and paid=0 and order_state between 10 and 60 "
            + "and (pay_type is null or (pay_type not like 'online_pending_%' and pay_type != 'table_checkout_offline'))")
    int subtractVoucherAmount(@Param("orderId") Long orderId, @Param("amount") BigDecimal amount);
    @Select("select table_code from yshop_store_order where id=#{orderId}")
    String selectTableCode(@Param("orderId") Long orderId);
}

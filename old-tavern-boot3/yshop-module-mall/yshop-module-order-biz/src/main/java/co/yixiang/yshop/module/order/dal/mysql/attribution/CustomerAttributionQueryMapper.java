package co.yixiang.yshop.module.order.dal.mysql.attribution;

import co.yixiang.yshop.module.order.controller.admin.attribution.AttributionSaleVO;
import org.apache.ibatis.annotations.*;
import java.time.LocalDate;
import java.util.List;

@Mapper
public interface CustomerAttributionQueryMapper {
    // 已删除/退款的订单仍能证明曾经发生过付款，不能重新认领为新客。
    @Select("SELECT COUNT(*) FROM yshop_store_order WHERE uid=#{member} AND paid=1 "
            + "AND (COALESCE(payable_amount,pay_price)<>0 OR COALESCE(payable_amount,pay_price) IS NULL) "
            + "OR (dine_model=2 AND paid=1 AND EXISTS (SELECT 1 FROM yshop_dine_order_batch b WHERE b.order_id=yshop_store_order.id AND b.member_id=#{member} AND b.payable_amount>0))")
    long historicalPayments(@Param("member") Long member);

    @Select("SELECT o.order_id AS order_no,f.employee_id,o.server_id AS actual_server_id,"
            + "CONCAT('C',a.id) AS member_reference,f.business_date,a.business_date AS bound_date,"
            + "COALESCE(o.payable_amount,o.pay_price) AS amount,"
            + "CASE WHEN o.payable_amount IS NOT NULL THEN '结账锁定金额' ELSE '历史payPrice回退（需核对）' END AS amount_source "
            + "FROM yshop_customer_order_attribution f JOIN yshop_store_order o ON o.id=f.order_id "
            + "JOIN yshop_customer_attribution a ON a.id=f.attribution_id AND a.member_id=f.member_id AND a.employee_id=f.employee_id "
            + "WHERE o.shop_id=#{shop} AND o.uid=f.member_id AND o.dine_type=1 AND o.paid=1 AND o.order_state=70 "
            + "AND o.deleted=0 AND f.deleted=0 AND a.deleted=0 AND COALESCE(o.is_system_del,0)=0 AND COALESCE(o.refund_status,0)=0 "
            + "AND (COALESCE(o.payable_amount,o.pay_price)>0 OR COALESCE(o.payable_amount,o.pay_price) IS NULL) "
            + "AND f.business_date>=#{start} AND f.business_date<=#{end} "
            + "UNION ALL SELECT o.order_id AS order_no,b.attribution_employee_id AS employee_id,b.operator_id AS actual_server_id,"
            + "CONCAT('C',a.id) AS member_reference,b.business_date,a.business_date AS bound_date,b.payable_amount AS amount,'批次已结账金额' AS amount_source "
            + "FROM yshop_dine_order_batch b JOIN yshop_store_order o ON o.id=b.order_id "
            + "JOIN yshop_customer_attribution a ON a.id=b.attribution_id AND a.member_id=b.member_id AND a.employee_id=b.attribution_employee_id "
            + "WHERE o.shop_id=#{shop} AND o.dine_model=2 AND o.paid=1 AND o.order_state=70 AND o.deleted=0 AND a.deleted=0 "
            + "AND COALESCE(o.is_system_del,0)=0 AND COALESCE(o.refund_status,0)=0 AND b.payable_amount>0 "
            + "AND b.business_date>=#{start} AND b.business_date<=#{end} ORDER BY business_date,order_no")
    List<AttributionSaleVO> sales(@Param("shop") Long shop, @Param("start") LocalDate start, @Param("end") LocalDate end);
}

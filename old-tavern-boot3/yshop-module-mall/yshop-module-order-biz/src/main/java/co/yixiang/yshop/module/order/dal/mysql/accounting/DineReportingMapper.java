package co.yixiang.yshop.module.order.dal.mysql.accounting;

import co.yixiang.yshop.module.order.controller.admin.reporting.SalesLine;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.DineProductionEventDO;
import org.apache.ibatis.annotations.*;
import java.time.*;
import java.util.List;

@Mapper
public interface DineReportingMapper {
    record Binding(Long orderId,Long operatorId) {}
    @Select("SELECT l.oid AS order_id,l.operator_id FROM yshop_store_order_status l JOIN yshop_store_order o ON o.id=l.oid "
            + "WHERE o.shop_id=#{shop} AND o.deleted=0 AND l.change_type='BIND_MEMBER' AND l.operator_id IS NOT NULL "
            + "AND l.change_time>=#{start} AND l.change_time<#{end}")
    List<Binding> bindings(@Param("shop") Long shop,@Param("start") LocalDateTime start,@Param("end") LocalDateTime end);
    @Select("SELECT o.id AS order_id,o.order_id AS order_no,o.create_time,o.table_id,o.table_code,CASE WHEN b.id IS NULL THEN o.server_id ELSE NULLIF(b.operator_id,0) END AS server_id,COALESCE(b.member_id,o.uid) AS member_id,b.id AS batch_id,"
            + "i.id AS item_id,i.product_id,i.title,i.spec,i.number AS quantity,i.price,COALESCE(b.payable_amount,o.payable_amount,o.pay_price) AS settled_amount,"
            + "CASE WHEN o.payable_amount IS NOT NULL THEN '结账锁定金额' ELSE '旧payPrice回退（需核对）' END AS amount_source,"
            + "s.category_id,s.unit_name,s.unit_cost FROM yshop_store_order o "
            + "LEFT JOIN yshop_store_order_cart_info i ON i.oid=o.id AND i.number>0 "
            + "LEFT JOIN yshop_dine_order_batch b ON b.id=i.batch_id AND b.order_id=o.id "
            + "LEFT JOIN yshop_dine_item_snapshot s ON s.item_id=i.id AND s.product_id=i.product_id AND s.deleted=0 "
            + "AND (s.spec=i.spec OR (s.spec IS NULL AND i.spec IS NULL)) "
            + "WHERE o.shop_id=#{shop} AND o.dine_type=1 AND o.paid=1 AND o.order_state=70 AND o.deleted=0 "
            + "AND COALESCE(o.refund_status,0)=0 AND COALESCE(o.is_system_del,0)=0 "
            + "AND o.create_time>=#{start} AND o.create_time<#{end} ORDER BY o.id,i.id")
    List<SalesLine> sales(@Param("shop") Long shop,@Param("start") LocalDateTime start,@Param("end") LocalDateTime end);

    @Select("SELECT e.* FROM yshop_dine_production_event e WHERE e.shop_id=#{shop} AND e.deleted=0 "
            + "AND e.business_date>=#{start} AND e.business_date<=#{end} ORDER BY e.business_date,e.maker_id,e.id")
    List<DineProductionEventDO> output(@Param("shop") Long shop,@Param("start") LocalDate start,@Param("end") LocalDate end);

    @Select("SELECT COALESCE(SUM(CASE WHEN i.number>COALESCE(e.completed,0)+COALESCE(s.inherited_output,0) THEN i.number-COALESCE(e.completed,0)-COALESCE(s.inherited_output,0) ELSE 0 END),0) "
            + "FROM yshop_store_order o JOIN yshop_store_order_cart_info i ON i.oid=o.id "
            + "LEFT JOIN yshop_dine_item_snapshot s ON s.item_id=i.id AND s.deleted=0 "
            + "LEFT JOIN (SELECT item_id,SUM(quantity) AS completed FROM yshop_dine_production_event WHERE deleted=0 GROUP BY item_id) e ON e.item_id=i.id "
            + "WHERE o.shop_id=#{shop} AND o.dine_type=1 AND o.deleted=0 AND i.made_time>=#{start} AND i.made_time<#{end}")
    long legacyQuantity(@Param("shop") Long shop,@Param("start") LocalDateTime start,@Param("end") LocalDateTime end);
}

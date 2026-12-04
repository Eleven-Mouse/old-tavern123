package co.yixiang.yshop.module.order.dal.mysql.storeorder;

import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.DineReceiptQueryVO;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.DineReceiptRespVO;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.DineReceiptSummaryVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface DineReceiptMapper {
    // 记录按到账时间筛选；后台隐藏的订单仍保留收款记录，不受 is_system_del 影响。
    String FILTERS = """
            FROM yshop_store_order
            WHERE dine_type = 1 AND paid = 1 AND order_state = 70 AND deleted = 0
              AND pay_type IN ('offline', 'weixin', 'alipay')
            <if test="shopId != null and shopId > 0">AND shop_id = #{shopId}</if>
            <if test="q.orderId != null and q.orderId != ''">AND order_id LIKE CONCAT('%', #{q.orderId}, '%')</if>
            <if test="q.tableCode != null and q.tableCode != ''">AND table_code LIKE CONCAT('%', #{q.tableCode}, '%')</if>
            <if test="q.payType != null">AND pay_type = #{q.payType}</if>
            <if test="q.startTime != null">AND COALESCE(pay_offline_time, pay_time) &gt;= #{q.startTime}</if>
            <if test="q.endTime != null">AND COALESCE(pay_offline_time, pay_time) &lt;= #{q.endTime}</if>
            """;

    @Select("""
            <script>
            SELECT order_id AS orderId, shop_name AS shopName, table_code AS tableCode,
                   COALESCE(payable_amount, pay_price, 0) AS amount, pay_type AS payType,
                   COALESCE(pay_offline_time, pay_time) AS paidTime,
                   CASE WHEN pay_type = 'offline' THEN pay_offline_operator_id END AS operatorId,
                   CASE WHEN payable_amount IS NULL THEN '历史支付金额' ELSE '结账快照' END AS amountSource
            """ + FILTERS + """
            ORDER BY COALESCE(pay_offline_time, pay_time) DESC, id DESC
            <if test="paged">LIMIT #{q.pageSize} OFFSET #{offset}</if>
            </script>
            """)
    List<DineReceiptRespVO> selectRows(@Param("q") DineReceiptQueryVO q, @Param("shopId") Long shopId,
                                       @Param("paged") boolean paged, @Param("offset") int offset);

    @Select("""
            <script>
            SELECT COUNT(*) AS count, COALESCE(SUM(COALESCE(payable_amount, pay_price, 0)), 0) AS amount,
                   COALESCE(SUM(CASE WHEN pay_type = 'offline' THEN COALESCE(payable_amount, pay_price, 0) ELSE 0 END), 0) AS offlineAmount,
                   COALESCE(SUM(CASE WHEN pay_type = 'weixin' THEN COALESCE(payable_amount, pay_price, 0) ELSE 0 END), 0) AS wechatAmount,
                   COALESCE(SUM(CASE WHEN pay_type = 'alipay' THEN COALESCE(payable_amount, pay_price, 0) ELSE 0 END), 0) AS alipayAmount
            """ + FILTERS + "</script>")
    DineReceiptSummaryVO selectSummary(@Param("q") DineReceiptQueryVO q, @Param("shopId") Long shopId);
}

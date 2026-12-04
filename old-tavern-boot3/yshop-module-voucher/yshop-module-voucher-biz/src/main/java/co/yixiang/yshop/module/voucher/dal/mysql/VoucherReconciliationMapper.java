package co.yixiang.yshop.module.voucher.dal.mysql;

import co.yixiang.yshop.module.voucher.controller.vo.*;
import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
public interface VoucherReconciliationMapper {
    String TABLE_CODE = "COALESCE(s.table_code, o.table_code, v.table_code)";
    // 汇总、分页和全量导出共用筛选；桌号优先营业会话，缺失时明确回退来源。
    String FILTER = """
         FROM yshop_voucher_redeem_log l
         LEFT JOIN yshop_voucher_check v ON v.id=l.voucher_check_id
         LEFT JOIN yshop_store_order o ON o.id=l.order_id
         LEFT JOIN yshop_table_business_session s ON s.id=l.table_session_id AND s.shop_id=o.shop_id
         WHERE l.deleted=0
         <if test="shopId != null and shopId > 0">AND o.shop_id=#{shopId}</if>
         <if test="q.platform != null">AND v.platform=#{q.platform}</if>
         <if test="q.operatorId != null">AND l.operator_id=#{q.operatorId}</if>
         <if test="q.action != null">AND l.action=#{q.action}</if>
         <if test="q.startTime != null">AND l.create_time &gt;= #{q.startTime}</if>
         <if test="q.endTime != null">AND l.create_time &lt;= #{q.endTime}</if>
         <if test="q.tableCode != null and q.tableCode != ''">AND
        """ + TABLE_CODE + "=#{q.tableCode}</if>";

    @Select("<script>SELECT l.id, l.voucher_check_id, v.voucher_code, v.platform, v.product_name, v.voucher_amount, v.verify_status, "
            + "l.order_id, o.order_id AS order_no, o.shop_id, " + TABLE_CODE + " AS table_code, "
            + "CASE WHEN s.table_code IS NOT NULL THEN '营业会话' WHEN o.table_code IS NOT NULL THEN '当前订单' "
            + "WHEN v.table_code IS NOT NULL THEN '当前券主档' ELSE '缺失' END AS table_source, "
            + "l.action, l.amount, l.before_status, l.after_status, l.operator_id, l.reason, l.platform_request_id, l.create_time, "
            + "CASE WHEN v.id IS NULL THEN '券主档缺失' WHEN o.id IS NULL THEN '订单缺失，门店归属不可验证' "
            + "WHEN o.deleted=1 OR v.deleted=1 THEN '关联主档或订单已软删除' ELSE '' END AS association_note "
            + FILTER + " ORDER BY l.create_time DESC, l.id DESC "
            + "<if test='limit != null'>LIMIT #{limit} OFFSET #{offset}</if></script>")
    List<VoucherReconciliationRow> rows(@Param("q") VoucherReconciliationQueryVO query, @Param("shopId") Long shopId,
                                        @Param("offset") long offset, @Param("limit") Integer limit);

    @Select("<script>SELECT COUNT(*) AS record_count, "
            + "COALESCE(SUM(CASE WHEN l.action=5 THEN 1 ELSE 0 END),0) AS pending_count, "
            + "COALESCE(SUM(CASE WHEN l.action=5 THEN l.amount ELSE 0 END),0) AS pending_amount, "
            + "COALESCE(SUM(CASE WHEN l.action=2 THEN 1 ELSE 0 END),0) AS redeem_log_count, "
            + "COALESCE(SUM(CASE WHEN l.action=2 THEN l.amount ELSE 0 END),0) AS redeem_log_amount, "
            + "COALESCE(SUM(CASE WHEN l.action=3 THEN 1 ELSE 0 END),0) AS cancel_log_count, "
            + "COALESCE(SUM(CASE WHEN l.action=3 THEN l.amount ELSE 0 END),0) AS cancel_log_amount " + FILTER + "</script>")
    VoucherReconciliationSummary summary(@Param("q") VoucherReconciliationQueryVO query, @Param("shopId") Long shopId);
}

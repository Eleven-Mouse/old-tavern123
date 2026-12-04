package co.yixiang.yshop.module.order.dal.mysql.storeorder;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface ConsumptionLotteryAdminMapper {
    String FILTER = """
            FROM yshop_consumption_lottery_entry e
            JOIN yshop_consumption_lottery_order s ON s.id=e.lottery_order_id
            JOIN yshop_store_order o ON o.id=e.order_id
            LEFT JOIN yshop_user u ON u.id=e.member_id
            WHERE 1=1
            <if test="orderNo != null and orderNo != ''">AND o.order_id LIKE CONCAT('%',#{orderNo},'%')</if>
            <if test="memberId != null">AND e.member_id=#{memberId}</if>
            <if test="start != null">AND s.confirmed_at &gt;= #{start}</if>
            <if test="end != null">AND s.confirmed_at &lt;= #{end}</if>
            <if test="status == 'WON'">AND e.prize_amount IS NOT NULL</if>
            <if test="status == 'PENDING'">AND e.qualified=1 AND e.prize_amount IS NULL AND s.deadline_at &gt; #{now}</if>
            <if test="status == 'EXPIRED'">AND e.qualified=1 AND e.prize_amount IS NULL AND s.deadline_at &lt;= #{now}</if>
            <if test="status == 'INELIGIBLE'">AND e.qualified=0</if>
            """;

    @Select("<script>SELECT COUNT(*) " + FILTER + "</script>")
    long count(@Param("orderNo") String orderNo, @Param("memberId") Long memberId,
               @Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
               @Param("status") String status, @Param("now") LocalDateTime now);

    @Select("""
            <script>SELECT e.id AS id, o.order_id AS orderNo, e.member_id AS memberId, u.nickname AS nickname,
            s.received_amount AS receivedAmount, s.customer_count AS customerCount, s.threshold_amount AS thresholdAmount,
            s.confirmed_at AS confirmedAt, s.deadline_at AS deadlineAt, e.qualified AS qualified,
            e.prize_amount AS prizeAmount, e.drawn_at AS drawnAt, e.grant_status AS grantStatus, e.grant_error AS grantError,
            CASE WHEN e.prize_amount IS NOT NULL THEN 'WON' WHEN e.qualified=0 THEN 'INELIGIBLE'
                 WHEN s.deadline_at &lt;= #{now} THEN 'EXPIRED' ELSE 'PENDING' END AS status
            """ + FILTER + " ORDER BY e.id DESC LIMIT #{size} OFFSET #{offset}</script>")
    List<Map<String, Object>> rows(@Param("orderNo") String orderNo, @Param("memberId") Long memberId,
            @Param("start") LocalDateTime start, @Param("end") LocalDateTime end, @Param("status") String status,
            @Param("now") LocalDateTime now, @Param("size") int size, @Param("offset") long offset);
}

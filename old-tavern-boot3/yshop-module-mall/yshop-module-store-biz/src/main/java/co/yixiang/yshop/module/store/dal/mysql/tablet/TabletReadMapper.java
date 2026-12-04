package co.yixiang.yshop.module.store.dal.mysql.tablet;

import co.yixiang.yshop.module.store.service.tablet.TabletSnapshot;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;

/** 出品屏只读投影：只选择必要展示字段，不返回订单、会员或券主档实体。 */
@Mapper
public interface TabletReadMapper {
    String ACTIVE = " o.shop_id = #{shopId} AND o.dine_type = 1 AND o.order_state BETWEEN 10 AND 60 AND o.deleted = 0 ";

    @Select("SELECT id FROM yshop_store_shop WHERE id = #{id} AND deleted = 0")
    Long shopExists(@Param("id") Long id);

    @Select("SELECT DISTINCT shop_id FROM yshop_table WHERE deleted = 0 LIMIT 2")
    List<Long> tableShopIds();

    @Select("SELECT id, table_code, area_name, status FROM yshop_table WHERE shop_id = #{shopId} AND deleted = 0 ORDER BY sort, id")
    List<TabletSnapshot.Table> tables(@Param("shopId") Long shopId);

    @Select("SELECT o.id, o.table_id, o.order_state, o.dine_model, o.state_version, o.mark, o.create_time FROM yshop_store_order o WHERE " + ACTIVE + " ORDER BY o.id")
    List<TabletSnapshot.Order> orders(@Param("shopId") Long shopId);

    @Select("""
        SELECT i.id, i.oid AS order_id, i.batch_id, i.title, i.spec, i.number, i.image, i.cart_info,
               CASE WHEN o.dine_model = 2 THEN batch.state ELSE o.order_state END AS batch_state,
               (SELECT GROUP_CONCAT(mt.tag ORDER BY mt.id SEPARATOR '、') FROM yshop_member_tag mt
                WHERE mt.customer_visible=1 AND mt.member_id=COALESCE(
                    (SELECT b.member_id FROM yshop_dine_order_batch b WHERE b.id=i.batch_id AND b.order_id=o.id),o.uid)) AS service_tags,
               p.ingredients, p.ingredient_pics, p.make_pics, prep.steps AS process_steps,
               CASE WHEN o.order_state >= 40 THEN 0
                    WHEN pr.id IS NOT NULL THEN LEAST(i.number - LEAST(i.number, pr.ready), pr.making)
                    WHEN o.order_state = 30 THEN i.number ELSE 0 END AS making,
               CASE WHEN o.order_state >= 40 THEN i.number
                    WHEN pr.id IS NOT NULL THEN LEAST(i.number, pr.ready) ELSE 0 END AS ready
        FROM yshop_store_order_cart_info i JOIN yshop_store_order o ON o.id = i.oid
        LEFT JOIN yshop_dine_order_batch batch ON batch.id = i.batch_id AND batch.order_id = o.id
        LEFT JOIN yshop_store_product p ON p.id = i.product_id AND p.shop_id = o.shop_id AND p.deleted = 0
        LEFT JOIN yshop_dine_production pr ON pr.item_id = i.id AND pr.product_id = i.product_id
             AND COALESCE(pr.spec, '') = COALESCE(i.spec, '') AND pr.deleted = 0
        LEFT JOIN yshop_product_preparation prep ON prep.product_id = p.id AND prep.deleted = 0
        WHERE
        """ + ACTIVE + " AND i.number > 0 ORDER BY i.id")
    List<TabletSnapshot.Item> items(@Param("shopId") Long shopId);

    @Select("""
        SELECT l.id, l.order_id, v.platform, l.amount AS used_amount, v.status, v.verify_status, l.action
        FROM yshop_voucher_redeem_log l
        JOIN yshop_voucher_check v ON v.id = l.voucher_check_id AND v.deleted = 0
        JOIN yshop_store_order o ON o.id = l.order_id
        WHERE l.deleted = 0 AND l.action IN (2, 3, 5) AND NOT EXISTS (
            SELECT 1 FROM yshop_voucher_redeem_log newer WHERE newer.voucher_check_id = l.voucher_check_id
            AND newer.order_id = l.order_id AND newer.id > l.id AND newer.deleted = 0 AND newer.action IN (2, 3, 5)
        ) AND
        """ + ACTIVE + " ORDER BY l.id")
    List<TabletSnapshot.Voucher> vouchers(@Param("shopId") Long shopId);

    @Select("""
        SELECT g.id, o.id AS order_id, g.remain_amount, g.expire_time
        FROM yshop_member_gift g JOIN yshop_store_order o ON o.uid = g.member_id AND o.uid > 0
        WHERE g.deleted = 0 AND g.status = 0 AND g.remain_amount > 0 AND
        """ + ACTIVE + " ORDER BY g.id")
    List<TabletSnapshot.Gift> gifts(@Param("shopId") Long shopId);

    @Select("""
        SELECT c.id, o.id AS order_id, c.value AS remain_amount, c.end_time AS expire_time
        FROM yshop_coupon_user c JOIN yshop_store_order o ON o.uid = c.user_id AND o.uid > 0
        WHERE c.deleted = 0 AND c.status = 0 AND
        """ + ACTIVE + " ORDER BY c.id")
    List<TabletSnapshot.Gift> coupons(@Param("shopId") Long shopId);
}

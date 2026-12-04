package co.yixiang.yshop.module.order.dal.mysql.storeorderstatus;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.module.order.dal.dataobject.storeorderstatus.StoreOrderStatusDO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

/**
 * 订单操作记录 Mapper
 *
 * @author yshop
 */
@Mapper
public interface StoreOrderStatusMapper extends BaseMapperX<StoreOrderStatusDO> {

    /**
     * 物理删除指定时间之前的订单操作日志
     *
     * 注意：绕过逻辑删除，属于物理删除；用于日志留存清理
     *
     * @param changeTime 操作时间上限
     * @param limit 删除条数，防止一次删除太多
     * @return 删除条数
     */
    @Delete("DELETE FROM yshop_store_order_status WHERE change_time < #{changeTime} LIMIT #{limit}")
    Integer deleteByChangeTimeLt(@Param("changeTime") LocalDateTime changeTime, @Param("limit") Integer limit);

}

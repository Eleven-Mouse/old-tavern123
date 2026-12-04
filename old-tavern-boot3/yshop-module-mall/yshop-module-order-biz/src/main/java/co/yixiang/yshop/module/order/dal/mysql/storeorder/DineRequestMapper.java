package co.yixiang.yshop.module.order.dal.mysql.storeorder;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.DineRequestDO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface DineRequestMapper extends BaseMapperX<DineRequestDO> {

    default DineRequestDO selectByRequestId(String requestId) {
        return selectOne(DineRequestDO::getRequestId, requestId);
    }

    @Insert("INSERT IGNORE INTO yshop_dine_request (request_id, table_id, operation, create_time) " +
            "VALUES (#{requestId}, #{tableId}, #{operation}, NOW())")
    int insertIgnore(@Param("requestId") String requestId, @Param("tableId") Long tableId,
                     @Param("operation") String operation);

    @Update("UPDATE yshop_dine_request SET order_id = #{orderId} WHERE id = #{id}")
    int updateOrderId(@Param("id") Long id, @Param("orderId") String orderId);

}

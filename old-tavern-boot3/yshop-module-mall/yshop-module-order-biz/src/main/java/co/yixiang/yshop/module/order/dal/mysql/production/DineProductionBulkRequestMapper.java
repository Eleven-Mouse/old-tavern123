package co.yixiang.yshop.module.order.dal.mysql.production;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineProductionBulkRequestDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface DineProductionBulkRequestMapper extends BaseMapperX<DineProductionBulkRequestDO> {
    // 锁桌前的未命中结果不能被 MyBatis 一级缓存复用到锁桌后的幂等复查。
    @Select("SELECT * FROM yshop_dine_production_bulk_request WHERE request_id=#{requestId} AND deleted=0")
    @Options(useCache = false, flushCache = Options.FlushCachePolicy.TRUE)
    DineProductionBulkRequestDO findRequest(@Param("requestId") String requestId);
}

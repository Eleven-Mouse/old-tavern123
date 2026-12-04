package co.yixiang.yshop.module.order.dal.mysql.production;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.module.order.dal.dataobject.production.DineProductionDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DineProductionMapper extends BaseMapperX<DineProductionDO> {
    @Select("SELECT shop_id FROM yshop_store_product WHERE id=#{id} AND deleted=0")
    Long productShop(@Param("id") Long id);
}


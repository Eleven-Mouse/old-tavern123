package co.yixiang.yshop.module.member.dal.mysql.bottle;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.module.member.dal.dataobject.bottle.BottleStorageDO;
import org.apache.ibatis.annotations.*;

@Mapper
public interface BottleStorageMapper extends BaseMapperX<BottleStorageDO> {
    @Select("SELECT * FROM yshop_bottle_storage WHERE id = #{id} FOR UPDATE")
    BottleStorageDO selectForUpdate(@Param("id") Long id);
}

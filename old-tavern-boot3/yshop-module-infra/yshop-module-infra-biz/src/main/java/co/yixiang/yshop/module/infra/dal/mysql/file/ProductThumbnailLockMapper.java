package co.yixiang.yshop.module.infra.dal.mysql.file;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ProductThumbnailLockMapper {

    @Select("SELECT storage FROM infra_file_config WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Integer lockStorage(@Param("id") Long id);

    @Select("SELECT id FROM infra_file_content WHERE config_id = #{configId} AND path = #{path} AND deleted = 0 ORDER BY id DESC LIMIT 1")
    String latestFileId(@Param("configId") Long configId, @Param("path") String path);
}

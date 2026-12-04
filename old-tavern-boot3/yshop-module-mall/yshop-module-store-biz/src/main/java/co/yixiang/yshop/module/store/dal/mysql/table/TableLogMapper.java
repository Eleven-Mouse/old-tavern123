package co.yixiang.yshop.module.store.dal.mysql.table;

import java.util.List;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.framework.mybatis.core.query.LambdaQueryWrapperX;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableLogDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 桌台操作日志 Mapper
 *
 * @author yshop
 */
@Mapper
public interface TableLogMapper extends BaseMapperX<TableLogDO> {

    default List<TableLogDO> selectListByTableId(Long tableId) {
        return selectList(new LambdaQueryWrapperX<TableLogDO>()
                .eq(TableLogDO::getTableId, tableId)
                .orderByDesc(TableLogDO::getId));
    }

}

package co.yixiang.yshop.module.store.dal.mysql.table;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.framework.mybatis.core.query.LambdaQueryWrapperX;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableSessionDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface TableSessionMapper extends BaseMapperX<TableSessionDO> {

    default TableSessionDO selectActiveByToken(String sessionToken) {
        return selectOne(new LambdaQueryWrapperX<TableSessionDO>()
                .eq(TableSessionDO::getSessionToken, sessionToken)
                .isNull(TableSessionDO::getClosedTime)
                .gt(TableSessionDO::getExpireTime, LocalDateTime.now()));
    }

    /** 调用方先锁桌台；使用当前读，防止等待桌台锁前的快照接受已失效凭证。 */
    default TableSessionDO selectActiveByTokenForUpdate(String sessionToken) {
        return selectOne(new LambdaQueryWrapperX<TableSessionDO>()
                .eq(TableSessionDO::getSessionToken, sessionToken)
                .isNull(TableSessionDO::getClosedTime)
                .gt(TableSessionDO::getExpireTime, LocalDateTime.now()).last("FOR UPDATE"));
    }

    @Update("UPDATE yshop_table_session SET closed_time = #{closedTime} " +
            "WHERE table_id = #{tableId} AND closed_time IS NULL AND expire_time > #{closedTime}")
    int closeActiveByTableId(@Param("tableId") Long tableId, @Param("closedTime") LocalDateTime closedTime);
}

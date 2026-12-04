package co.yixiang.yshop.module.store.dal.mysql.table;

import java.util.List;

import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.framework.mybatis.core.query.LambdaQueryWrapperX;
import co.yixiang.yshop.module.store.controller.admin.table.vo.TablePageReqVO;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 桌台管理 Mapper
 *
 * @author yshop
 */
@Mapper
public interface TableMapper extends BaseMapperX<TableDO> {

    default PageResult<TableDO> selectPage(TablePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<TableDO>()
                .eqIfPresent(TableDO::getShopId, reqVO.getShopId())
                .likeIfPresent(TableDO::getAreaName, reqVO.getAreaName())
                .eqIfPresent(TableDO::getStatus, reqVO.getStatus())
                .orderByAsc(TableDO::getSort)
                .orderByAsc(TableDO::getId));
    }

    default TableDO selectByQrToken(String qrToken) {
        return selectOne(TableDO::getQrToken, qrToken);
    }

    default TableDO selectByShopIdAndTableCode(Long shopId, String tableCode) {
        return selectOne(new LambdaQueryWrapperX<TableDO>()
                .eq(TableDO::getShopId, shopId)
                .eq(TableDO::getTableCode, tableCode));
    }

    default List<TableDO> selectListByShop(Long shopId) {
        return selectList(new LambdaQueryWrapperX<TableDO>()
                .eqIfPresent(TableDO::getShopId, shopId)
                .orderByAsc(TableDO::getSort)
                .orderByAsc(TableDO::getId));
    }

}

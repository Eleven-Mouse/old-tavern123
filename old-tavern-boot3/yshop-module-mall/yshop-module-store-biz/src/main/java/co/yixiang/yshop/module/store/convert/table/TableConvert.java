package co.yixiang.yshop.module.store.convert.table;

import java.util.List;

import co.yixiang.yshop.framework.common.pojo.PageResult;
import org.mapstruct.Mapper;
import org.mapstruct.factory.Mappers;
import co.yixiang.yshop.module.store.controller.admin.table.vo.*;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;

/**
 * 桌台管理 Convert
 *
 * @author yshop
 */
@Mapper
public interface TableConvert {

    TableConvert INSTANCE = Mappers.getMapper(TableConvert.class);

    TableDO convert(TableCreateReqVO bean);

    TableDO convert(TableUpdateReqVO bean);

    TableRespVO convert(TableDO bean);

    List<TableRespVO> convertList(List<TableDO> list);

    PageResult<TableRespVO> convertPage(PageResult<TableDO> page);

}

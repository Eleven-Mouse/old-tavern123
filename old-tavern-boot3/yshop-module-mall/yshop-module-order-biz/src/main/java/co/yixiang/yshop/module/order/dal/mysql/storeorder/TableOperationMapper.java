package co.yixiang.yshop.module.order.dal.mysql.storeorder;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.TableOperationDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface TableOperationMapper extends BaseMapperX<TableOperationDO> {}

package co.yixiang.yshop.module.order.dal.mysql.attribution;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.module.order.dal.dataobject.attribution.CustomerOrderAttributionDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface CustomerOrderAttributionMapper extends BaseMapperX<CustomerOrderAttributionDO> {}

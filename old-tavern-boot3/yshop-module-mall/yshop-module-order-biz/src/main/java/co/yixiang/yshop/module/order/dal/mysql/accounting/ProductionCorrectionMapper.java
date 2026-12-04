package co.yixiang.yshop.module.order.dal.mysql.accounting;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.ProductionCorrectionDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ProductionCorrectionMapper extends BaseMapperX<ProductionCorrectionDO> {}

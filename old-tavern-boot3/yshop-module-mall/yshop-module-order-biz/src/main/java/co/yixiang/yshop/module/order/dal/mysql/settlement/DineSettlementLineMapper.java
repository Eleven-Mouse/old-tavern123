package co.yixiang.yshop.module.order.dal.mysql.settlement;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.module.order.dal.dataobject.settlement.DineSettlementLineDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface DineSettlementLineMapper extends BaseMapperX<DineSettlementLineDO> {}

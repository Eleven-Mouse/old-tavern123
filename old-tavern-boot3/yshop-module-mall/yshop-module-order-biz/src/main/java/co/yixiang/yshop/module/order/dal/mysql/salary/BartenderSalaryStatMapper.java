package co.yixiang.yshop.module.order.dal.mysql.salary;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.module.order.dal.dataobject.salary.BartenderSalaryStatDO;
import org.apache.ibatis.annotations.Mapper;

/** 主调出杯薪酬日统计 Mapper。 */
@Mapper
public interface BartenderSalaryStatMapper extends BaseMapperX<BartenderSalaryStatDO> {
}

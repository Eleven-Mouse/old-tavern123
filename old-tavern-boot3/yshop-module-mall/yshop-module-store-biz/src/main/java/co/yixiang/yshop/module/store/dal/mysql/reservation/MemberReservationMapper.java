package co.yixiang.yshop.module.store.dal.mysql.reservation;

import co.yixiang.yshop.framework.mybatis.core.mapper.BaseMapperX;
import co.yixiang.yshop.framework.mybatis.core.query.LambdaQueryWrapperX;
import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.store.dal.dataobject.reservation.MemberReservationDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper public interface MemberReservationMapper extends BaseMapperX<MemberReservationDO> {
    default PageResult<MemberReservationDO> selectPage(Integer pageNo, Integer pageSize, Long memberId, Integer status) {
        PageParam pageParam = new PageParam();
        pageParam.setPageNo(pageNo);
        pageParam.setPageSize(pageSize);
        return selectPage(pageParam, new LambdaQueryWrapperX<MemberReservationDO>()
                .eqIfPresent(MemberReservationDO::getMemberId, memberId).eqIfPresent(MemberReservationDO::getStatus, status)
                .orderByDesc(MemberReservationDO::getPriority).orderByDesc(MemberReservationDO::getId));
    }
}

package co.yixiang.yshop.module.store.service.reservation;

import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.store.controller.app.reservation.vo.ReservationCreateReqVO;
import co.yixiang.yshop.module.store.dal.dataobject.reservation.MemberReservationDO;
public interface MemberReservationService {
    Long create(Long memberId, ReservationCreateReqVO req); PageResult<MemberReservationDO> page(Integer pageNo, Integer pageSize, Long memberId, Integer status);
    void updateStatus(Long id, Long operatorId, Integer status, String cancelReason);
}

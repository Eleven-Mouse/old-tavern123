package co.yixiang.yshop.module.store.service.reservation;

import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.store.controller.app.reservation.vo.ReservationCreateReqVO;
import co.yixiang.yshop.module.store.dal.dataobject.reservation.MemberReservationDO;
import co.yixiang.yshop.module.store.dal.mysql.reservation.MemberReservationMapper;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;
import co.yixiang.yshop.module.store.dal.mysql.table.TableMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;

import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.store.enums.ErrorCodeConstants.RESERVATION_CONTENT_INVALID;
import static co.yixiang.yshop.module.store.enums.ErrorCodeConstants.RESERVATION_STATUS_INVALID;
import static co.yixiang.yshop.module.store.enums.ErrorCodeConstants.TABLE_NOT_EXISTS;

@Service public class MemberReservationServiceImpl implements MemberReservationService {
    @Resource private MemberReservationMapper mapper;
    @Resource private TableMapper tableMapper;
    public Long create(Long memberId, ReservationCreateReqVO req) {
        boolean needsTable = req.getReservationType() == 1 || req.getReservationType() == 3;
        boolean needsProducts = req.getReservationType() == 2 || req.getReservationType() == 3;
        if ((needsTable && req.getTableId() == null) || (needsProducts && (req.getProductItems() == null || req.getProductItems().isBlank()))) {
            throw exception(RESERVATION_CONTENT_INVALID);
        }
        if (needsTable) {
            TableDO table = tableMapper.selectById(req.getTableId());
            if (table == null || !table.getShopId().equals(req.getShopId())) {
                throw exception(TABLE_NOT_EXISTS);
            }
        }
        MemberReservationDO reservation = new MemberReservationDO(); reservation.setMemberId(memberId); reservation.setShopId(req.getShopId()); reservation.setReservationType(req.getReservationType()); reservation.setTableId(req.getTableId()); reservation.setArriveTime(req.getArriveTime()); reservation.setPartySize(req.getPartySize()); reservation.setProductItems(req.getProductItems()); reservation.setContactMobile(req.getContactMobile()); reservation.setRemark(req.getRemark()); reservation.setStatus(0); reservation.setPriority(1); mapper.insert(reservation); return reservation.getId();
    }
    public PageResult<MemberReservationDO> page(Integer pageNo, Integer pageSize, Long memberId, Integer status) { return mapper.selectPage(pageNo, pageSize, memberId, status); }
    public void updateStatus(Long id, Long operatorId, Integer status, String cancelReason) { MemberReservationDO r = mapper.selectById(id); boolean valid = r != null && ((r.getStatus() == 0 && (status == 1 || status == 3)) || (r.getStatus() == 1 && status == 2)); if (!valid) throw exception(RESERVATION_STATUS_INVALID); r.setStatus(status); r.setConfirmedBy(operatorId); r.setConfirmedTime(LocalDateTime.now()); r.setCancelReason(cancelReason); mapper.updateById(r); }
}

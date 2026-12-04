package co.yixiang.yshop.module.store.service.reservation;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.store.controller.app.reservation.vo.ReservationCreateReqVO;
import co.yixiang.yshop.module.store.dal.dataobject.reservation.MemberReservationDO;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;
import co.yixiang.yshop.module.store.dal.mysql.reservation.MemberReservationMapper;
import co.yixiang.yshop.module.store.dal.mysql.table.TableMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberReservationServiceImplTest {

    @InjectMocks
    private MemberReservationServiceImpl service;
    @Mock
    private MemberReservationMapper reservationMapper;
    @Mock
    private TableMapper tableMapper;

    @Test
    void create_shouldPersistTableAndProductReservation() {
        ReservationCreateReqVO request = new ReservationCreateReqVO();
        request.setReservationType(3);
        request.setShopId(10L);
        request.setTableId(101L);
        request.setArriveTime(LocalDateTime.now().plusDays(1));
        request.setPartySize(4);
        request.setProductItems("[{\"productId\":1,\"count\":2}]");
        when(tableMapper.selectById(101L)).thenReturn(TableDO.builder().id(101L).shopId(10L).build());
        doAnswer(invocation -> {
            invocation.getArgument(0, MemberReservationDO.class).setId(9L);
            return 1;
        }).when(reservationMapper).insert(any(MemberReservationDO.class));

        assertEquals(9L, service.create(1L, request));

        ArgumentCaptor<MemberReservationDO> reservation = ArgumentCaptor.forClass(MemberReservationDO.class);
        verify(reservationMapper).insert(reservation.capture());
        assertEquals(1L, reservation.getValue().getMemberId());
        assertEquals(0, reservation.getValue().getStatus());
    }

    @Test
    void create_shouldRejectTableFromAnotherShop() {
        ReservationCreateReqVO request = new ReservationCreateReqVO();
        request.setReservationType(1);
        request.setShopId(10L);
        request.setTableId(101L);
        request.setArriveTime(LocalDateTime.now().plusDays(1));
        when(tableMapper.selectById(101L)).thenReturn(TableDO.builder().id(101L).shopId(11L).build());

        assertThrows(ServiceException.class, () -> service.create(1L, request));
    }
}

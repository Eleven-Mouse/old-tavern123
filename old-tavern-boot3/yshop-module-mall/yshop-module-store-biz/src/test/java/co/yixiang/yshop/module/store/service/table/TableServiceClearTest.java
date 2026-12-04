package co.yixiang.yshop.module.store.service.table;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.api.table.TableOrderStateApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.store.controller.admin.table.vo.TableOperateReqVO;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;
import co.yixiang.yshop.module.store.dal.mysql.table.TableMapper;
import co.yixiang.yshop.module.store.dal.mysql.table.TableSessionMapper;
import co.yixiang.yshop.module.store.dal.redis.table.TableStatusRedisDAO;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class TableServiceClearTest {
    @Test
    void activeOrdersPreventDeletionEvenWithoutCurrentOrder() {
        TableServiceImpl service = new TableServiceImpl();
        TableMapper tables = mock(TableMapper.class);
        TableOrderStateApi orders = mock(TableOrderStateApi.class);
        TableRuntimeApi runtime = mock(TableRuntimeApi.class);
        ReflectionTestUtils.setField(service, "tableMapper", tables);
        ReflectionTestUtils.setField(service, "tableOrderStateApi", orders);
        ReflectionTestUtils.setField(service, "tableRuntimeApi", runtime);
        when(tables.selectById(1L)).thenReturn(TableDO.builder().id(1L).build());
        when(orders.activeOrders(1L)).thenReturn(List.of(new TableOrderStateApi.OrderState(2L, 60)));
        assertThrows(ServiceException.class, () -> service.deleteTable(1L));
        verify(runtime).lockTables(List.of(1L));
        verify(tables, never()).deleteById(1L);
    }

    @Test
    void deleteWithoutActiveOrdersRetainsExistingBehavior() {
        TableServiceImpl service = new TableServiceImpl();
        TableMapper tables = mock(TableMapper.class);
        TableOrderStateApi orders = mock(TableOrderStateApi.class);
        TableRuntimeApi runtime = mock(TableRuntimeApi.class);
        TableSessionMapper sessions = mock(TableSessionMapper.class);
        TableStatusRedisDAO cache = mock(TableStatusRedisDAO.class);
        ReflectionTestUtils.setField(service, "tableMapper", tables);
        ReflectionTestUtils.setField(service, "tableOrderStateApi", orders);
        ReflectionTestUtils.setField(service, "tableRuntimeApi", runtime);
        ReflectionTestUtils.setField(service, "tableSessionMapper", sessions);
        ReflectionTestUtils.setField(service, "tableStatusRedisDAO", cache);
        when(tables.selectById(1L)).thenReturn(TableDO.builder().id(1L).shopId(1L).build());
        when(orders.activeOrders(1L)).thenReturn(List.of());
        service.deleteTable(1L);
        verify(tables).deleteById(1L);
        verify(cache).remove(1L, 1L);
    }

    @Test
    void existingCurrentOrderStillPreventsDeletion() {
        TableServiceImpl service = new TableServiceImpl();
        TableMapper tables = mock(TableMapper.class);
        ReflectionTestUtils.setField(service, "tableMapper", tables);
        ReflectionTestUtils.setField(service, "tableRuntimeApi", mock(TableRuntimeApi.class));
        when(tables.selectById(1L)).thenReturn(TableDO.builder().id(1L).currentOrderId(2L).build());
        assertThrows(ServiceException.class, () -> service.deleteTable(1L));
        verify(tables, never()).deleteById(1L);
    }

    @Test
    void activeOrdersPreventClearEvenWithoutCurrentOrder() {
        TableServiceImpl service = new TableServiceImpl();
        TableMapper tables = mock(TableMapper.class);
        TableOrderStateApi orders = mock(TableOrderStateApi.class);
        TableRuntimeApi runtime = mock(TableRuntimeApi.class);
        ReflectionTestUtils.setField(service, "tableMapper", tables);
        ReflectionTestUtils.setField(service, "tableOrderStateApi", orders);
        ReflectionTestUtils.setField(service, "tableRuntimeApi", runtime);
        when(tables.selectById(1L)).thenReturn(TableDO.builder().id(1L).build());
        when(orders.activeOrders(1L)).thenReturn(List.of(new TableOrderStateApi.OrderState(2L, 60)));
        TableOperateReqVO request = new TableOperateReqVO();
        request.setTableId(1L); request.setAction(5);
        assertThrows(ServiceException.class, () -> service.operate(request));
        verify(runtime, never()).refresh(anyLong(), anyBoolean());
    }

    @Test
    void legacyTransfersAreRejected() {
        TableServiceImpl service = new TableServiceImpl();
        ReflectionTestUtils.setField(service, "tableRuntimeApi", mock(TableRuntimeApi.class));
        for (int action : List.of(2, 3, 4)) {
            TableOperateReqVO request = new TableOperateReqVO();
            request.setTableId(1L); request.setFromTableId(2L); request.setAction(action);
            assertThrows(ServiceException.class, () -> service.operate(request));
        }
    }
}

package co.yixiang.yshop.module.store.service.table;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.store.dal.dataobject.table.*;
import co.yixiang.yshop.module.store.dal.mysql.table.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TableSessionIssuanceTest {
    @Test
    void guestScanAndStaffContextBothBindCredentialsToBusinessSession() {
        for (boolean guest : new boolean[]{true, false}) {
            var service = new AppTableServiceImpl();
            var tables = mock(TableMapper.class); var access = mock(TableSessionMapper.class);
            var runtime = mock(TableRuntimeApi.class); var tableService = mock(TableService.class);
            ReflectionTestUtils.setField(service, "tableMapper", tables);
            ReflectionTestUtils.setField(service, "tableSessionMapper", access);
            ReflectionTestUtils.setField(service, "tableRuntimeApi", runtime);
            ReflectionTestUtils.setField(service, "tableService", tableService);
            var table = TableDO.builder().id(1L).shopId(1L).tableCode("A01").qrToken("qr").status(1).build();
            when(tables.selectByQrToken("qr")).thenReturn(table);
            when(tables.selectById(1L)).thenReturn(table);
            when(tableService.validateForOrder(1L, 1L)).thenReturn(table);
            when(runtime.ensureBusinessSession(1L)).thenReturn(100L);
            if (guest) assertNotNull(service.scan("qr").getSessionToken());
            else assertNotNull(service.createStaffSession(1L));
            var saved = ArgumentCaptor.forClass(TableSessionDO.class);
            verify(access).insert(saved.capture());
            assertEquals(1L, saved.getValue().getTableId());
            assertEquals(100L, saved.getValue().getBusinessSessionId());
            verify(runtime).lockTables(java.util.List.of(1L));
        }
    }

    @Test
    void validateOrderUsesLockedCurrentTableRatherThanEarlierSnapshot() {
        var service = new TableServiceImpl();
        var tables = mock(TableMapper.class); var runtime = mock(TableRuntimeApi.class);
        ReflectionTestUtils.setField(service, "tableMapper", tables);
        ReflectionTestUtils.setField(service, "tableRuntimeApi", runtime);
        when(tables.selectById(1L)).thenReturn(TableDO.builder().id(1L).shopId(1L).status(2).build());
        when(tables.selectOne(any())).thenReturn(TableDO.builder().id(1L).shopId(1L).status(6).build());
        assertThrows(ServiceException.class, () -> service.validateForOrder(1L, 1L));
        verify(runtime).lockTables(java.util.List.of(1L));
        verify(tables, never()).selectById(1L);
        verify(tables, never()).updateById(any(TableDO.class));
    }
}

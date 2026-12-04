package co.yixiang.yshop.module.store.api.table;

import co.yixiang.yshop.module.store.dal.dataobject.table.*;
import co.yixiang.yshop.module.store.dal.mysql.table.*;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TableBillContextIsolationTest {
    @Test
    void closedUnboundTokenMustNotReadReopenedTableBill() {
        var tables = mock(TableMapper.class);
        var sessions = mock(TableBusinessSessionMapper.class);
        var access = mock(TableSessionMapper.class);
        var service = new TableBillContextApiImpl(tables, sessions, access);
        when(tables.selectById(1L)).thenReturn(TableDO.builder().id(1L).shopId(1L).tableCode("A01").build());
        when(access.selectOne(any())).thenReturn(TableSessionDO.builder().tableId(1L)
                .closedTime(LocalDateTime.now()).expireTime(LocalDateTime.now().plusHours(1)).build());
        var reopened = new TableBusinessSessionDO(); reopened.setId(999L); reopened.setTableId(1L);
        when(sessions.selectOne(any())).thenReturn(reopened);

        assertNull(service.billContextByToken(1L, "old-token"));
        verifyNoInteractions(sessions);
    }

    @Test
    void closedMergedTokenCannotReadEitherNewSourceOrTargetBill() {
        var tables = mock(TableMapper.class); var sessions = mock(TableBusinessSessionMapper.class); var access = mock(TableSessionMapper.class);
        var service = new TableBillContextApiImpl(tables, sessions, access);
        when(tables.selectById(1L)).thenReturn(TableDO.builder().id(1L).shopId(1L).build());
        when(access.selectOne(any())).thenReturn(TableSessionDO.builder().tableId(1L).businessSessionId(100L).closedTime(LocalDateTime.now()).build());
        var original = new TableBusinessSessionDO(); original.setId(100L); original.setTableId(1L);
        original.setMergedIntoId(200L); original.setClosedTime(LocalDateTime.now());
        when(sessions.selectById(100L)).thenReturn(original);
        assertNull(service.billContextByToken(1L, "old-token"));
        verify(sessions, never()).selectOne(any());
        verify(sessions, never()).selectById(200L);
    }

    @Test
    void ordinaryHistoricalTokenReadsItsExactSessionAfterTableReopens() {
        var tables = mock(TableMapper.class); var sessions = mock(TableBusinessSessionMapper.class); var access = mock(TableSessionMapper.class);
        var service = new TableBillContextApiImpl(tables, sessions, access);
        when(tables.selectById(1L)).thenReturn(TableDO.builder().id(1L).shopId(1L).build());
        when(access.selectOne(any())).thenReturn(TableSessionDO.builder().tableId(1L).businessSessionId(100L).closedTime(LocalDateTime.now()).build());
        var original = new TableBusinessSessionDO(); original.setId(100L); original.setTableId(1L); original.setClosedTime(LocalDateTime.now());
        when(sessions.selectById(100L)).thenReturn(original);
        assertEquals(100L, service.billContextByToken(1L, "old-token").sessionId());
        verify(sessions, never()).selectOne(any());
    }
}

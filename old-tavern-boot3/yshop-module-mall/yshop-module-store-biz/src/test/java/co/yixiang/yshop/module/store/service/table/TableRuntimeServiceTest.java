package co.yixiang.yshop.module.store.service.table;

import co.yixiang.yshop.module.infra.api.websocket.WebSocketSenderApi;
import co.yixiang.yshop.module.order.api.table.TableOrderStateApi;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableBusinessSessionDO;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableSessionDO;
import co.yixiang.yshop.module.store.dal.mysql.table.TableBusinessSessionMapper;
import co.yixiang.yshop.module.store.dal.mysql.table.TableMapper;
import co.yixiang.yshop.module.store.dal.mysql.table.TableSessionMapper;
import co.yixiang.yshop.module.store.dal.redis.table.TableStatusRedisDAO;
import org.junit.jupiter.api.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TableRuntimeServiceTest {
    @BeforeAll
    static void initLambdaMetadata() {
        var configuration = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        for (Class<?> type : List.of(TableDO.class, TableBusinessSessionDO.class, TableSessionDO.class)) {
            com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                    new org.apache.ibatis.builder.MapperBuilderAssistant(configuration, type.getSimpleName()), type);
        }
    }

    @BeforeEach
    void initSynchronization() {
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void mergeKeepsSourceAccessAndLinksItToPrimarySession() {
        var fixture = fixture();
        var source = session(100L, 1L);
        var target = TableDO.builder().id(2L).shopId(1L).tableCode("B02").status(2).build();
        when(fixture.sessions.selectOne(any())).thenReturn(source, null);
        when(fixture.tables.selectById(2L)).thenReturn(target);
        when(fixture.sessions.insert(any())).thenAnswer(call -> {
            call.<TableBusinessSessionDO>getArgument(0).setId(200L); return 1;
        });

        fixture.service.transferSession(1L, 2L, true);

        assertEquals(200L, source.getMergedIntoId());
        assertNull(source.getClosedTime());
        verify(fixture.sessions).updateById(source);
        verify(fixture.access, never()).update(isNull(), any());
    }

    @Test
    void sourceTableMirrorsPrimaryOrderUntilCommonSettlementCloses() {
        var fixture = fixture();
        var sourceTable = TableDO.builder().id(1L).shopId(1L).tableCode("A01").status(2).build();
        var primaryTable = TableDO.builder().id(2L).shopId(1L).tableCode("B02").status(4).currentOrderId(20L).build();
        var sourceSession = session(100L, 1L); sourceSession.setMergedIntoId(200L);
        var primarySession = session(200L, 2L);
        when(fixture.tables.selectOne(any())).thenReturn(sourceTable);
        when(fixture.tables.selectById(1L)).thenReturn(sourceTable);
        when(fixture.tables.selectById(2L)).thenReturn(primaryTable);
        when(fixture.orders.activeOrders(1L)).thenReturn(List.of());
        when(fixture.orders.activeOrders(2L)).thenReturn(List.of(new TableOrderStateApi.OrderState(20L, 40)));
        when(fixture.sessions.selectOne(any())).thenReturn(sourceSession);
        when(fixture.sessions.selectById(200L)).thenReturn(primarySession);

        fixture.service.refresh(1L, false);

        assertEquals(4, sourceTable.getStatus());
        assertEquals(20L, sourceTable.getCurrentOrderId());
        verify(fixture.access, never()).update(isNull(), any());
    }

    @Test
    void settlingPrimaryClosesAndClearsAllLinkedSourceTables() {
        var fixture = fixture();
        var primaryTable = TableDO.builder().id(2L).shopId(1L).tableCode("B02").status(5).currentOrderId(20L).build();
        var sourceTable = TableDO.builder().id(1L).shopId(1L).tableCode("A01").status(5).currentOrderId(20L).build();
        var primarySession = session(200L, 2L);
        var sourceSession = session(100L, 1L); sourceSession.setMergedIntoId(200L);
        when(fixture.tables.selectOne(any())).thenReturn(primaryTable);
        when(fixture.tables.selectById(2L)).thenReturn(primaryTable);
        when(fixture.tables.selectById(1L)).thenReturn(sourceTable);
        when(fixture.orders.activeOrders(2L)).thenReturn(List.of());
        when(fixture.sessions.selectOne(any())).thenReturn(primarySession);
        when(fixture.sessions.selectList(any())).thenReturn(List.of(primarySession), List.of(sourceSession));

        fixture.service.refresh(2L, true);

        assertEquals(0, primaryTable.getStatus());
        assertEquals(0, sourceTable.getStatus());
        assertNull(primaryTable.getCurrentOrderId());
        assertNull(sourceTable.getCurrentOrderId());
        assertNotNull(sourceSession.getClosedTime());
        verify(fixture.access, times(2)).update(isNull(), any());
        verify(fixture.tables, times(2)).update(isNull(), any());
    }

    @Test
    void paymentKeepsPrimaryAndMergedTablesOccupiedUntilExplicitClear() {
        var fixture = fixture();
        var primary = TableDO.builder().id(2L).shopId(1L).tableCode("B02").status(5).currentOrderId(20L).build();
        var source = TableDO.builder().id(1L).shopId(1L).tableCode("A01").status(5).currentOrderId(20L).build();
        var primarySession = session(200L, 2L);
        var sourceSession = session(100L, 1L); sourceSession.setMergedIntoId(200L);
        when(fixture.tables.selectOne(any())).thenReturn(primary);
        when(fixture.tables.selectById(2L)).thenReturn(primary);
        when(fixture.tables.selectById(1L)).thenReturn(source);
        when(fixture.sessions.selectOne(any())).thenReturn(primarySession);
        when(fixture.sessions.selectList(any())).thenReturn(List.of(sourceSession));
        fixture.service.markSettled(2L);
        assertEquals(6, primary.getStatus()); assertEquals(6, source.getStatus());
        assertNull(primary.getCurrentOrderId()); assertNull(source.getCurrentOrderId());
        assertNull(primarySession.getClosedTime()); assertNull(sourceSession.getClosedTime());
        verify(fixture.access, never()).update(isNull(), any());
    }

    @Test
    void changeTableMovesSessionAndSyncsTableCode() {
        var fixture = fixture();
        var source = session(100L, 1L);
        var target = TableDO.builder().id(2L).shopId(1L).tableCode("B02").status(2).build();
        when(fixture.sessions.selectOne(any())).thenReturn(source);
        when(fixture.tables.selectById(2L)).thenReturn(target);

        fixture.service.transferSession(1L, 2L, false);

        assertEquals(2L, source.getTableId());
        assertEquals("B02", source.getTableCode());
        verify(fixture.sessions).updateById(source);
        verify(fixture.access).update(isNull(), any());
    }

    private static TableBusinessSessionDO session(Long id, Long tableId) {
        var session = new TableBusinessSessionDO();
        session.setId(id); session.setTableId(tableId); session.setShopId(1L);
        session.setTableCode(tableId == 1L ? "A01" : "B02"); session.setOpenedTime(LocalDateTime.now());
        return session;
    }

    @Test
    void releaseEndsOnlyExpectedSourceSessionAndInvalidatesItsAccess() {
        var f = fixture();
        var source = TableDO.builder().id(1L).shopId(1L).tableCode("A01").status(3).currentOrderId(10L).openedTime(LocalDateTime.now()).build();
        var target = TableDO.builder().id(2L).shopId(1L).tableCode("B02").status(3).currentOrderId(20L).build();
        when(f.tables.selectOne(any())).thenReturn(source, target);
        when(f.tables.selectById(1L)).thenReturn(source);
        when(f.sessions.selectOne(any())).thenReturn(session(100L, 1L), session(200L, 2L));
        when(f.sessions.selectList(any())).thenReturn(List.of());
        when(f.sessions.update(isNull(), any())).thenReturn(1);

        f.service.releaseMergedSource(1L, 2L, 100L, 200L);

        assertEquals(0, source.getStatus());
        assertNull(source.getCurrentOrderId()); assertNull(source.getOpenedTime());
        assertEquals(3, target.getStatus()); assertEquals(20L, target.getCurrentOrderId());
        verify(f.access).update(isNull(), argThat(w -> {
            var update = (com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<TableSessionDO>) w;
            return update.getSqlSegment().contains("closed_time IS NULL") && update.getParamNameValuePairs().containsValue(1L);
        }));
        verify(f.sessions).update(isNull(), argThat(w -> {
            var update = (com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<TableBusinessSessionDO>) w;
            return update.getSqlSet().contains("merged_into_id") && update.getSqlSet().contains("closed_time")
                    && update.getSqlSegment().contains("closed_time IS NULL")
                    && update.getParamNameValuePairs().containsValue(100L) && update.getParamNameValuePairs().containsValue(200L);
        }));
    }

    @Test
    void releaseRejectsNewSessionOldGroupOrUnmovedOrders() {
        for (int mode = 0; mode < 3; mode++) {
            var f = fixture();
            var source = session(mode == 0 ? 101L : 100L, 1L);
            if (mode == 1) source.setMergedIntoId(200L);
            when(f.tables.selectOne(any())).thenReturn(TableDO.builder().id(1L).build(), TableDO.builder().id(2L).build());
            when(f.sessions.selectOne(any())).thenReturn(source, session(200L, 2L));
            when(f.orders.activeOrders(1L)).thenReturn(mode == 2 ? List.of(new TableOrderStateApi.OrderState(10L, 20)) : List.of());
            assertThrows(co.yixiang.yshop.framework.common.exception.ServiceException.class,
                    () -> f.service.releaseMergedSource(1L, 2L, 100L, 200L));
            verify(f.access, never()).update(isNull(), any());
            verify(f.tables, never()).update(isNull(), any());
        }
    }

    @Test
    void boundTokenCannotWriteIntoReopenedBusinessSession() {
        var f = fixture();
        when(f.access.selectActiveByTokenForUpdate("old")).thenReturn(TableSessionDO.builder().tableId(1L).businessSessionId(100L).build());
        when(f.sessions.selectOne(any())).thenReturn(session(101L, 1L));
        assertThrows(co.yixiang.yshop.framework.common.exception.ServiceException.class, () -> f.service.validateAccess(1L, "old"));
    }

    @Test
    void paymentAndClearOfTargetDoNotUpdateReusedSourceTable() {
        var f = fixture();
        var target = TableDO.builder().id(2L).shopId(1L).status(5).currentOrderId(20L).build();
        when(f.tables.selectOne(any())).thenReturn(target);
        when(f.tables.selectById(2L)).thenReturn(target);
        when(f.sessions.selectOne(any())).thenReturn(session(200L, 2L));
        // 已关闭的并桌源会话不在有效关联查询内，原桌即使重新开台也不属于目标桌组。
        when(f.sessions.selectList(any())).thenReturn(List.of());
        f.service.markSettled(2L);
        assertEquals(6, target.getStatus());
        f.service.refresh(2L, true);
        assertEquals(0, target.getStatus());
        verify(f.tables, never()).selectById(1L);
        verify(f.access).update(isNull(), argThat(w -> {
            w.getSqlSegment();
            return ((com.baomidou.mybatisplus.core.conditions.AbstractWrapper<?, ?, ?>) w).getParamNameValuePairs().containsValue(2L);
        }));
    }

    private static Fixture fixture() {
        var tables = mock(TableMapper.class);
        var sessions = mock(TableBusinessSessionMapper.class);
        var access = mock(TableSessionMapper.class);
        var orders = mock(TableOrderStateApi.class);
        var service = new TableRuntimeService(tables, sessions, access, orders,
                mock(TableStatusRedisDAO.class), mock(WebSocketSenderApi.class));
        return new Fixture(service, tables, sessions, access, orders);
    }

    private record Fixture(TableRuntimeService service, TableMapper tables, TableBusinessSessionMapper sessions,
                           TableSessionMapper access, TableOrderStateApi orders) {}
}

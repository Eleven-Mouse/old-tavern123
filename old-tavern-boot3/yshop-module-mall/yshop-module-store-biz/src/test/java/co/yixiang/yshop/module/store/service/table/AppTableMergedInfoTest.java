package co.yixiang.yshop.module.store.service.table;

import co.yixiang.yshop.module.store.controller.app.table.vo.AppTableVO;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableBusinessSessionDO;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;
import co.yixiang.yshop.module.store.dal.mysql.table.TableBusinessSessionMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 桌台列表快照的并桌标记：源桌展示挂靠主桌桌号，主桌会话关闭后不再标记。 */
class AppTableMergedInfoTest {

    private AppTableServiceImpl serviceWith(TableBusinessSessionMapper sessions) {
        AppTableServiceImpl service = new AppTableServiceImpl();
        TableService tables = mock(TableService.class);
        when(tables.getTableList(1L)).thenReturn(List.of(
                TableDO.builder().id(5L).shopId(1L).tableCode("A05").status(2).build(),
                TableDO.builder().id(6L).shopId(1L).tableCode("A06").status(3).build()));
        ReflectionTestUtils.setField(service, "tableService", tables);
        ReflectionTestUtils.setField(service, "tableBusinessSessionMapper", sessions);
        return service;
    }

    @Test
    void mergedSourceTableListsPrimaryTableCode() {
        TableBusinessSessionDO merged = new TableBusinessSessionDO();
        merged.setId(66L); merged.setTableId(5L); merged.setMergedIntoId(77L);
        TableBusinessSessionDO primary = new TableBusinessSessionDO();
        primary.setId(77L); primary.setTableId(6L); primary.setTableCode("A06");
        TableBusinessSessionMapper sessions = mock(TableBusinessSessionMapper.class);
        when(sessions.selectList(any())).thenReturn(List.of(merged), List.of(primary));
        List<AppTableVO> result = serviceWith(sessions).getTableList(1L);
        AppTableVO source = result.stream().filter(vo -> vo.getTableId().equals(5L)).findFirst().orElseThrow();
        AppTableVO primaryTable = result.stream().filter(vo -> vo.getTableId().equals(6L)).findFirst().orElseThrow();
        assertEquals("A06", source.getMergedIntoTableCode());
        assertEquals(6L, source.getMergedIntoTableId());
        assertNull(primaryTable.getMergedIntoTableCode());
        assertNull(primaryTable.getMergedIntoTableId());
    }

    @Test
    void closedPrimarySessionIsNotMarked() {
        TableBusinessSessionDO merged = new TableBusinessSessionDO();
        merged.setId(66L); merged.setTableId(5L); merged.setMergedIntoId(77L);
        TableBusinessSessionDO closed = new TableBusinessSessionDO();
        closed.setId(77L); closed.setTableId(6L); closed.setTableCode("A06");
        closed.setClosedTime(LocalDateTime.now());
        TableBusinessSessionMapper sessions = mock(TableBusinessSessionMapper.class);
        when(sessions.selectList(any())).thenReturn(List.of(merged), List.of(closed));
        List<AppTableVO> result = serviceWith(sessions).getTableList(1L);
        result.forEach(vo -> {
            assertNull(vo.getMergedIntoTableCode());
            assertNull(vo.getMergedIntoTableId());
        });
    }

    @Test
    void mergedLabelUsesCurrentTableCodeEvenWhenSessionSnapshotIsStale() {
        // 主桌会话经换桌迁移后 table_code 快照已过期（仍为旧桌号），列表标记须以桌台当前桌号为准
        TableBusinessSessionDO merged = new TableBusinessSessionDO();
        merged.setId(66L); merged.setTableId(5L); merged.setMergedIntoId(77L);
        TableBusinessSessionDO stalePrimary = new TableBusinessSessionDO();
        stalePrimary.setId(77L); stalePrimary.setTableId(6L); stalePrimary.setTableCode("A05");
        TableBusinessSessionMapper sessions = mock(TableBusinessSessionMapper.class);
        when(sessions.selectList(any())).thenReturn(List.of(merged), List.of(stalePrimary));
        List<AppTableVO> result = serviceWith(sessions).getTableList(1L);
        AppTableVO source = result.stream().filter(vo -> vo.getTableId().equals(5L)).findFirst().orElseThrow();
        assertEquals(6L, source.getMergedIntoTableId());
        assertEquals("A06", source.getMergedIntoTableCode());
    }

    @Test
    void withoutMergedSessionsNoExtraLookup() {
        TableBusinessSessionMapper sessions = mock(TableBusinessSessionMapper.class);
        when(sessions.selectList(any())).thenReturn(List.of());
        serviceWith(sessions).getTableList(1L);
        verify(sessions, times(1)).selectList(any());
    }
}

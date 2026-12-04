package co.yixiang.yshop.module.store.service.tablet;

import co.yixiang.yshop.module.store.framework.tablet.TabletSocketRegistry;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.mockito.Mockito.*;
import java.util.Map;

class TabletSyncServiceTest {
    private final TabletSocketRegistry sockets = mock(TabletSocketRegistry.class);
    private final TabletSyncService service = new TabletSyncService(sockets);

    private TransactionTemplate transaction() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:tablet-sync;DB_CLOSE_DELAY=-1");
        return new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @Test
    void refreshFromOrderAfterCommitStillPublishes() {
        transaction().executeWithoutResult(status -> {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { service.refresh(2L); }
            });
            verifyNoInteractions(sockets);
        });
        verify(sockets).refresh(2L);
        verifyNoMoreInteractions(sockets);
    }

    @Test
    void refreshWaitsForCommitAndDoesNotPublishOnRollback() {
        transaction().executeWithoutResult(status -> {
            service.refresh(2L);
            verifyNoInteractions(sockets);
        });
        verify(sockets).refresh(2L);
        clearInvocations(sockets);
        transaction().executeWithoutResult(status -> {
            service.refresh(2L);
            status.setRollbackOnly();
        });
        verifyNoInteractions(sockets);
    }

    @Test
    void refreshWithoutTransactionPublishesImmediately() {
        service.refresh(2L);
        verify(sockets).refresh(2L);
    }

    @Test
    void tracedRefreshPreservesCommitBoundaryAndDoesNotSendOnRollback() {
        var trace = new co.yixiang.yshop.module.store.api.tablet.OrderTimingTrace("sample-12345678", 3L, 2L, 9L, 100L, 0L);
        transaction().executeWithoutResult(status -> {
            service.refreshWithTiming(2L, trace);
            verifyNoInteractions(sockets);
        });
        verify(sockets).refreshWithTiming(2L, trace);
        clearInvocations(sockets);
        transaction().executeWithoutResult(status -> {
            service.refreshWithTiming(2L, trace);
            status.setRollbackOnly();
        });
        verifyNoInteractions(sockets);
    }

    @Test
    void orderDeltaWaitsForCommitAndKeepsPayload() {
        var payload = Map.<String, Object>of("orderId", 3L, "tableId", 2L);
        var trace = new co.yixiang.yshop.module.store.api.tablet.OrderTimingTrace("sample-12345678", 3L, 2L, 9L, 100L, 0L);
        transaction().executeWithoutResult(status -> {
            service.syncOrder(2L, payload, trace);
            verifyNoInteractions(sockets);
        });
        verify(sockets).syncOrder(2L, payload, trace);
    }
}

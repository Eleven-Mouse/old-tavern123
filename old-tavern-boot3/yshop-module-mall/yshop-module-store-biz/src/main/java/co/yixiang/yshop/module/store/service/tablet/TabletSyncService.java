package co.yixiang.yshop.module.store.service.tablet;

import co.yixiang.yshop.module.store.api.tablet.TabletSyncApi;
import co.yixiang.yshop.module.store.framework.tablet.TabletSocketRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@RequiredArgsConstructor
public class TabletSyncService implements TabletSyncApi {
    private final TabletSocketRegistry sockets;

    @Override
    public void refresh(Long shopId) {
        refreshWithTiming(shopId, null);
    }

    @Override
    public void refreshWithTiming(Long shopId, co.yixiang.yshop.module.store.api.tablet.OrderTimingTrace timing) {
        if (shopId == null) return;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                // 订单会在 afterCommit 中调用本方法，此时新登记的 afterCommit 已错过执行。
                @Override public void afterCompletion(int status) {
                    if (status == STATUS_COMMITTED) {
                        if (timing == null) sockets.refresh(shopId); else sockets.refreshWithTiming(shopId, timing);
                    }
                }
            });
        } else if (timing == null) sockets.refresh(shopId); else sockets.refreshWithTiming(shopId, timing);
    }

    @Override
    public void syncOrder(Long shopId, java.util.Map<String, Object> order,
                          co.yixiang.yshop.module.store.api.tablet.OrderTimingTrace timing) {
        if (shopId == null || order == null) return;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status == STATUS_COMMITTED) sockets.syncOrder(shopId, order, timing);
                }
            });
        } else sockets.syncOrder(shopId, order, timing);
    }
}

package co.yixiang.yshop.module.store.api.table;

import java.time.LocalDateTime;
import java.util.List;

/** 所有营业操作先按桌台ID升序加锁，再读取订单。调用方必须处于事务中。 */
public interface TableRuntimeApi {
    List<TableState> lockTables(List<Long> ids);
    /** 锁定主桌及其仍有效的并桌源桌，锁顺序仍按桌台 ID 升序。 */
    List<TableState> lockTableGroup(Long tableId);
    void refresh(Long tableId, boolean closeWhenEmpty);
    /** 全部结清后保留营业会话，等待员工实际清台。 */
    void markSettled(Long tableId);
    void transferSession(Long sourceId, Long targetId, boolean merge);
    /** 校验已锁定桌台的营业会话，旧版挂靠桌组不得参与搬迁式并桌。 */
    void requireIndependentSession(Long tableId, Long expectedSessionId);
    /** 订单迁移成功后结束源营业会话并释放原桌，历史并入关系仅供追溯。 */
    void releaseMergedSource(Long sourceId, Long targetId, Long sourceSessionId, Long targetSessionId);
    void validateAccess(Long tableId, String token);
    /** 为已加锁的空桌创建或返回营业会话，供分桌新主单绑定。 */
    Long ensureBusinessSession(Long tableId);
    /** 并桌源桌解析到共同点单的目标桌；普通桌返回自身。调用方在写入前仍须锁定返回的全部桌台。 */
    Long resolvePrimaryTableId(Long tableId);
    record TableState(Long id, Long shopId, String tableCode, Integer status,
                      Long currentOrderId, LocalDateTime openedTime) {}
}

package co.yixiang.yshop.module.store.service.table;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.module.infra.api.websocket.WebSocketSenderApi;
import co.yixiang.yshop.module.order.api.table.TableOrderStateApi;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.store.dal.dataobject.table.*;
import co.yixiang.yshop.module.store.dal.mysql.table.*;
import co.yixiang.yshop.module.store.dal.redis.table.TableStatusRedisDAO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.time.LocalDateTime;
import java.util.*;

import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.store.enums.ErrorCodeConstants.TABLE_SESSION_INVALID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class TableRuntimeService implements TableRuntimeApi {
    private final TableMapper tables;
    private final TableBusinessSessionMapper sessions;
    private final TableSessionMapper accessSessions;
    private final TableOrderStateApi orders;
    private final TableStatusRedisDAO cache;
    private final WebSocketSenderApi sender;

    @Override
    public List<TableState> lockTables(List<Long> ids) {
        List<TableState> result = new ArrayList<>();
        for (Long id : ids.stream().distinct().sorted().toList()) {
            TableDO table = tables.selectOne(new LambdaQueryWrapper<TableDO>().eq(TableDO::getId, id).last("FOR UPDATE"));
            if (table == null) throw new ServiceException(400, "桌台不存在");
            result.add(new TableState(table.getId(), table.getShopId(), table.getTableCode(), table.getStatus(),
                    table.getCurrentOrderId(), table.getOpenedTime()));
        }
        return result;
    }

    @Override
    public List<TableState> lockTableGroup(Long tableId) {
        Long primaryTableId = resolvePrimaryTableId(tableId);
        List<Long> ids = new ArrayList<>();
        ids.add(primaryTableId);
        TableBusinessSessionDO primary = activeSession(primaryTableId);
        if (primary != null) {
            sessions.selectList(new LambdaQueryWrapper<TableBusinessSessionDO>()
                    .eq(TableBusinessSessionDO::getMergedIntoId, primary.getId())
                    .isNull(TableBusinessSessionDO::getClosedTime))
                    .forEach(source -> ids.add(source.getTableId()));
        }
        return lockTables(ids);
    }

    @Override
    public void validateAccess(Long tableId, String token) {
        TableSessionDO session = token == null ? null : accessSessions.selectActiveByTokenForUpdate(token);
        if (session == null || !tableId.equals(session.getTableId()))
            throw exception(TABLE_SESSION_INVALID);
        if (session.getBusinessSessionId() != null) {
            TableBusinessSessionDO business = activeSessionForUpdate(tableId);
            if (business == null || !Objects.equals(business.getId(), session.getBusinessSessionId()))
                throw exception(TABLE_SESSION_INVALID);
        }
    }

    @Override
    public Long ensureBusinessSession(Long tableId) {
        lockTables(List.of(tableId));
        TableDO table = tables.selectOne(new LambdaQueryWrapper<TableDO>().eq(TableDO::getId, tableId).last("FOR UPDATE"));
        return ensureSession(table).getId();
    }

    @Override
    @Transactional(propagation = Propagation.SUPPORTS, readOnly = true)
    public Long resolvePrimaryTableId(Long tableId) {
        TableBusinessSessionDO source = activeSession(tableId);
        if (source == null || source.getMergedIntoId() == null) return tableId;
        TableBusinessSessionDO primary = sessions.selectById(source.getMergedIntoId());
        return primary == null || primary.getClosedTime() != null ? tableId : primary.getTableId();
    }

    private TableBusinessSessionDO activeSession(Long id) {
        return sessions.selectOne(new LambdaQueryWrapper<TableBusinessSessionDO>()
                .eq(TableBusinessSessionDO::getTableId, id).isNull(TableBusinessSessionDO::getClosedTime));
    }

    private TableBusinessSessionDO activeSessionForUpdate(Long id) {
        return sessions.selectOne(new LambdaQueryWrapper<TableBusinessSessionDO>()
                .eq(TableBusinessSessionDO::getTableId, id).isNull(TableBusinessSessionDO::getClosedTime).last("FOR UPDATE"));
    }

    private TableBusinessSessionDO ensureSession(TableDO table) {
        TableBusinessSessionDO session = activeSessionForUpdate(table.getId());
        if (session == null) {
            session = new TableBusinessSessionDO();
            session.setTableId(table.getId()); session.setShopId(table.getShopId());
            session.setTableCode(table.getTableCode());
            session.setOpenedTime(Optional.ofNullable(table.getOpenedTime()).orElse(LocalDateTime.now()));
            sessions.insert(session);
        }
        return session;
    }

    @Override
    public void refresh(Long tableId, boolean closeWhenEmpty) {
        lockTables(List.of(tableId));
        TableDO table = tables.selectById(tableId);
        List<TableOrderStateApi.OrderState> active = orders.activeOrders(tableId);
        TableBusinessSessionDO currentSession = activeSessionForUpdate(tableId);
        if (active.isEmpty() && currentSession != null && currentSession.getMergedIntoId() != null) {
            TableBusinessSessionDO primary = sessions.selectById(currentSession.getMergedIntoId());
            if (primary != null && primary.getClosedTime() == null) {
                TableDO primaryTable = tables.selectById(primary.getTableId());
                List<TableOrderStateApi.OrderState> primaryOrders = orders.activeOrders(primary.getTableId());
                if (primaryTable != null && !primaryOrders.isEmpty()) {
                    table.setStatus(primaryTable.getStatus());
                    table.setCurrentOrderId(primaryOrders.get(0).id());
                    if (table.getOpenedTime() == null) table.setOpenedTime(currentSession.getOpenedTime());
                    persistAndNotify(table);
                    return;
                }
            }
        }
        if (active.isEmpty() && closeWhenEmpty) {
            table.setStatus(0); table.setCurrentOrderId(null); table.setOpenedTime(null);
            List<TableBusinessSessionDO> closing = sessions.selectList(new LambdaQueryWrapper<TableBusinessSessionDO>()
                    .eq(TableBusinessSessionDO::getTableId, tableId).isNull(TableBusinessSessionDO::getClosedTime));
            sessions.update(null, new LambdaUpdateWrapper<TableBusinessSessionDO>()
                    .eq(TableBusinessSessionDO::getTableId, tableId).isNull(TableBusinessSessionDO::getClosedTime)
                    .set(TableBusinessSessionDO::getClosedTime, LocalDateTime.now()));
            closeAccess(tableId);
            for (TableBusinessSessionDO primary : closing) closeMergedSources(primary.getId());
        } else if (!active.isEmpty()) {
            int earliest = active.stream().mapToInt(TableOrderStateApi.OrderState::state).min().orElse(10);
            table.setStatus(earliest < 30 ? 2 : earliest == 30 ? 3 : earliest < 60 ? 4 : 5);
            Long primary = active.stream().map(TableOrderStateApi.OrderState::id)
                    .filter(id -> id.equals(table.getCurrentOrderId())).findFirst().orElse(active.get(0).id());
            table.setCurrentOrderId(primary);
            if (table.getOpenedTime() == null) table.setOpenedTime(LocalDateTime.now());
            TableBusinessSessionDO session = ensureSession(table);
            session.setPrimaryOrderId(primary); sessions.updateById(session);
            orders.bindSession(tableId, session.getId());
        } else if (table.getStatus() != 0) {
            ensureSession(table);
        }
        persistAndNotify(table);
    }

    @Override
    public void markSettled(Long tableId) {
        lockTableGroup(tableId);
        if (!orders.activeOrders(tableId).isEmpty()) {
            refresh(tableId, false);
            return;
        }
        TableDO table = tables.selectById(tableId);
        TableBusinessSessionDO session = activeSessionForUpdate(tableId);
        if (session == null) return;
        table.setStatus(6); table.setCurrentOrderId(null);
        persistAndNotify(table);
        for (TableBusinessSessionDO source : sessions.selectList(new LambdaQueryWrapper<TableBusinessSessionDO>()
                .eq(TableBusinessSessionDO::getMergedIntoId, session.getId()).isNull(TableBusinessSessionDO::getClosedTime))) {
            TableDO linked = tables.selectById(source.getTableId());
            if (linked == null) continue;
            linked.setStatus(6); linked.setCurrentOrderId(null);
            persistAndNotify(linked);
        }
    }

    private void closeMergedSources(Long primarySessionId) {
        List<TableBusinessSessionDO> linked = sessions.selectList(new LambdaQueryWrapper<TableBusinessSessionDO>()
                .eq(TableBusinessSessionDO::getMergedIntoId, primarySessionId).isNull(TableBusinessSessionDO::getClosedTime));
        for (TableBusinessSessionDO source : linked) {
            source.setClosedTime(LocalDateTime.now());
            sessions.updateById(source);
            closeAccess(source.getTableId());
            TableDO sourceTable = tables.selectById(source.getTableId());
            if (sourceTable == null) continue;
            sourceTable.setStatus(0); sourceTable.setCurrentOrderId(null); sourceTable.setOpenedTime(null);
            persistAndNotify(sourceTable);
        }
    }

    private void persistAndNotify(TableDO table) {
        Long tableId = table.getId();
        // 显式set才能清空MyBatis默认忽略的null字段。
        tables.update(null, new LambdaUpdateWrapper<TableDO>().eq(TableDO::getId, tableId)
                .set(TableDO::getStatus, table.getStatus()).set(TableDO::getCurrentOrderId, table.getCurrentOrderId())
                .set(TableDO::getOpenedTime, table.getOpenedTime()));
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try {
                    cache.upsert(table.getShopId(), table);
                    // 客户端收到失效通知后重新取快照，不使用乱序事件覆盖状态。
                    sender.sendObject(UserTypeEnum.ADMIN.getValue(), "table-sync", Map.of("tableId", tableId));
                } catch (Exception e) { log.warn("桌台刷新通知失败，客户端将通过快照补齐，tableId={}", tableId, e); }
            }
        });
    }

    private void closeAccess(Long tableId) {
        accessSessions.update(null, new LambdaUpdateWrapper<TableSessionDO>()
                .eq(TableSessionDO::getTableId, tableId).isNull(TableSessionDO::getClosedTime)
                .set(TableSessionDO::getClosedTime, LocalDateTime.now()));
    }

    @Override
    public void requireIndependentSession(Long tableId, Long expectedSessionId) {
        TableBusinessSessionDO session = sessions.selectOne(new LambdaQueryWrapper<TableBusinessSessionDO>()
                .eq(TableBusinessSessionDO::getTableId, tableId).isNull(TableBusinessSessionDO::getClosedTime).last("FOR UPDATE"));
        if (session == null || !Objects.equals(session.getId(), expectedSessionId))
            throw new ServiceException(409, "桌台已重新开台，请刷新后重试");
        if (session.getMergedIntoId() != null || !sessions.selectList(new LambdaQueryWrapper<TableBusinessSessionDO>()
                .eq(TableBusinessSessionDO::getMergedIntoId, session.getId())
                .isNull(TableBusinessSessionDO::getClosedTime)).isEmpty())
            throw new ServiceException(409, "存在旧版并桌关系，请先由员工核对处理");
    }

    @Override
    public void releaseMergedSource(Long sourceId, Long targetId, Long sourceSessionId, Long targetSessionId) {
        lockTables(List.of(sourceId, targetId));
        requireIndependentSession(sourceId, sourceSessionId);
        requireIndependentSession(targetId, targetSessionId);
        if (!orders.activeOrders(sourceId).isEmpty()) throw new ServiceException(409, "源桌仍有未结订单，不能释放");
        int changed = sessions.update(null, new LambdaUpdateWrapper<TableBusinessSessionDO>()
                .eq(TableBusinessSessionDO::getId, sourceSessionId).eq(TableBusinessSessionDO::getTableId, sourceId)
                .isNull(TableBusinessSessionDO::getClosedTime)
                .set(TableBusinessSessionDO::getMergedIntoId, targetSessionId)
                .set(TableBusinessSessionDO::getClosedTime, LocalDateTime.now()));
        if (changed != 1) throw new ServiceException(409, "源桌营业会话已变化，请刷新后重试");
        closeAccess(sourceId);
        TableDO source = tables.selectById(sourceId);
        source.setStatus(0); source.setCurrentOrderId(null); source.setOpenedTime(null);
        persistAndNotify(source);
    }

    @Override
    public void transferSession(Long sourceId, Long targetId, boolean merge) {
        TableBusinessSessionDO source = activeSession(sourceId);
        TableDO target = tables.selectById(targetId);
        if (source != null) {
            if (merge) {
                TableBusinessSessionDO primary = ensureSession(target);
                source.setMergedIntoId(primary.getId());
            } else {
                source.setTableId(targetId);
                // 会话行整体迁移到目标桌，桌号快照必须同步，否则后续并桌标记会显示旧桌号
                source.setTableCode(target.getTableCode());
            }
            sessions.updateById(source);
        }
        if (!merge) closeAccess(sourceId);
    }
}

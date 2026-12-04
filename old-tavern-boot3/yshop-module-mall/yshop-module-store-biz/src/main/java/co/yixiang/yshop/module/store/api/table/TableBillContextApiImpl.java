package co.yixiang.yshop.module.store.api.table;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableBusinessSessionDO;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableSessionDO;
import co.yixiang.yshop.module.store.dal.mysql.table.TableBusinessSessionMapper;
import co.yixiang.yshop.module.store.dal.mysql.table.TableMapper;
import co.yixiang.yshop.module.store.dal.mysql.table.TableSessionMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class TableBillContextApiImpl implements TableBillContextApi {
    private final TableMapper tables;
    private final TableBusinessSessionMapper sessions;
    private final TableSessionMapper accessSessions;

    @Override
    public Context current(Long tableId) {
        var table = tables.selectById(tableId);
        if (table == null) throw new ServiceException(404, "桌台不存在");
        var session = sessions.selectOne(new LambdaQueryWrapper<TableBusinessSessionDO>()
                .eq(TableBusinessSessionDO::getTableId, tableId)
                .isNull(TableBusinessSessionDO::getClosedTime));
        return context(table, session);
    }

    @Override
    public Context billContextByToken(Long tableId, String token) {
        if (token == null) return null;
        var table = tables.selectById(tableId);
        if (table == null) return null;
        TableSessionDO access = accessSessions.selectOne(new LambdaQueryWrapper<TableSessionDO>()
                .eq(TableSessionDO::getSessionToken, token).eq(TableSessionDO::getTableId, tableId)
                .gt(TableSessionDO::getExpireTime, LocalDateTime.now()).last("LIMIT 1"));
        if (access == null || !tableId.equals(access.getTableId())) return null;
        if (access.getBusinessSessionId() != null) {
            TableBusinessSessionDO bound = sessions.selectById(access.getBusinessSessionId());
            if (bound == null || !tableId.equals(bound.getTableId())) return null;
            // 并桌关闭的旧凭证需重新扫码；普通清台后的历史只读只定位原会话。
            if (access.getClosedTime() != null && bound.getMergedIntoId() != null) return null;
            if (access.getClosedTime() == null && bound.getClosedTime() != null) return null;
            return context(table, bound);
        }
        // 老凭证没有可靠的历史归属，关闭后不得按“最近一轮消费”猜测账单。
        if (access.getClosedTime() != null) return null;
        TableBusinessSessionDO active = sessions.selectOne(new LambdaQueryWrapper<TableBusinessSessionDO>()
                .eq(TableBusinessSessionDO::getTableId, tableId).isNull(TableBusinessSessionDO::getClosedTime));
        if (active != null) return context(table, active);
        return null;
    }

    private Context context(co.yixiang.yshop.module.store.dal.dataobject.table.TableDO table,
                            TableBusinessSessionDO session) {
        if (session == null) return new Context(table.getId(), table.getShopId(), table.getTableCode(), null);
        if (session.getMergedIntoId() != null) {
            TableBusinessSessionDO primary = sessions.selectById(session.getMergedIntoId());
            if (primary != null) {
                var primaryTable = tables.selectById(primary.getTableId());
                if (primaryTable != null) return new Context(primaryTable.getId(), primary.getShopId(),
                        primary.getTableCode(), primary.getId());
            }
        }
        return new Context(table.getId(), session.getShopId(), session.getTableCode(), session.getId());
    }
}

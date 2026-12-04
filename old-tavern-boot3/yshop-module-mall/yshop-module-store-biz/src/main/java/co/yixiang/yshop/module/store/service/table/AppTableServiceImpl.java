package co.yixiang.yshop.module.store.service.table;

import co.yixiang.yshop.module.store.controller.app.table.vo.AppTableVO;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableBusinessSessionDO;
import co.yixiang.yshop.module.store.dal.mysql.table.TableBusinessSessionMapper;
import co.yixiang.yshop.module.store.dal.mysql.table.TableMapper;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableSessionDO;
import co.yixiang.yshop.module.store.dal.mysql.table.TableSessionMapper;
import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Map;
import java.time.LocalDateTime;
import java.util.stream.Collectors;

import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.store.enums.ErrorCodeConstants.TABLE_QR_TOKEN_INVALID;

/**
 * 用户 APP - 桌台 Service 实现类
 *
 * @author yshop
 */
@Service
@Validated
public class AppTableServiceImpl implements AppTableService {

    @Resource
    private TableMapper tableMapper;
    @Resource
    private TableService tableService;
    @Resource
    private TableSessionMapper tableSessionMapper;
    @Resource
    private TableBusinessSessionMapper tableBusinessSessionMapper;
    @Resource
    private co.yixiang.yshop.module.store.api.table.TableRuntimeApi tableRuntimeApi;

    @Override
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public AppTableVO scan(String qrToken) {
        TableDO table = tableMapper.selectByQrToken(qrToken);
        if (table == null) {
            throw exception(TABLE_QR_TOKEN_INVALID);
        }
        tableRuntimeApi.lockTables(List.of(table.getId()));
        // 空台自动开台
        table = tableService.validateForOrder(table.getId(), table.getShopId());
        // 防止桌码重置与扫码并发时，旧码在重置后继续签发会话。
        TableDO current = tableMapper.selectById(table.getId());
        if (current == null || !qrToken.equals(current.getQrToken())) {
            throw exception(TABLE_QR_TOKEN_INVALID);
        }
        AppTableVO vo = convert(table);
        vo.setSessionToken(createSession(table.getId()));
        return vo;
    }

    @Override
    public void validateSession(Long tableId, String sessionToken) {
        if (tableId == null || sessionToken == null || sessionToken.isBlank()) {
            throw exception(TABLE_QR_TOKEN_INVALID);
        }
        TableSessionDO session = tableSessionMapper.selectActiveByToken(sessionToken);
        if (session == null || !tableId.equals(session.getTableId())) {
            throw exception(TABLE_QR_TOKEN_INVALID);
        }
    }

    @Override
    public void attachSessionOrder(String sessionToken, Long tableId) {
        TableSessionDO session = tableSessionMapper.selectActiveByToken(sessionToken);
        TableDO table = tableMapper.selectById(tableId);
        if (session != null && table != null && table.getCurrentOrderId() != null) {
            tableSessionMapper.updateById(TableSessionDO.builder().id(session.getId()).orderId(table.getCurrentOrderId()).build());
        }
    }

    @Override
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public String createStaffSession(Long tableId) {
        tableRuntimeApi.lockTables(List.of(tableId));
        TableDO table = tableMapper.selectById(tableId);
        if (table == null) {
            throw exception(TABLE_QR_TOKEN_INVALID);
        }
        tableService.validateForOrder(tableId, table.getShopId());
        return createSession(tableId);
    }

    private String createSession(Long tableId) {
        String token = IdUtil.fastSimpleUUID();
        tableSessionMapper.insert(TableSessionDO.builder().tableId(tableId).sessionToken(token)
                .businessSessionId(tableRuntimeApi.ensureBusinessSession(tableId))
                .expireTime(LocalDateTime.now().plusHours(2)).build());
        return token;
    }

    @Override
    public List<AppTableVO> getTableList(Long shopId) {
        List<TableDO> tableList = tableService.getTableList(shopId);
        List<AppTableVO> result = tableList.stream()
                .map(this::convert).collect(Collectors.toList());
        attachMergedInfo(tableList, result);
        return result;
    }

    /** 并桌源桌列表快照标记挂靠主桌；仅员工端桌台列表使用，顾客扫码单桌路径不改动。 */
    private void attachMergedInfo(List<TableDO> tableList, List<AppTableVO> result) {
        List<Long> tableIds = tableList.stream().map(TableDO::getId).toList();
        if (tableIds.isEmpty()) return;
        List<TableBusinessSessionDO> merged = tableBusinessSessionMapper.selectList(
                new LambdaQueryWrapper<TableBusinessSessionDO>()
                        .in(TableBusinessSessionDO::getTableId, tableIds)
                        .isNotNull(TableBusinessSessionDO::getMergedIntoId)
                        .isNull(TableBusinessSessionDO::getClosedTime));
        if (merged.isEmpty()) return;
        Map<Long, TableBusinessSessionDO> primaryById = tableBusinessSessionMapper.selectList(
                new LambdaQueryWrapper<TableBusinessSessionDO>().in(TableBusinessSessionDO::getId,
                        merged.stream().map(TableBusinessSessionDO::getMergedIntoId).distinct().toList()))
                .stream().collect(Collectors.toMap(TableBusinessSessionDO::getId, session -> session));
        Map<Long, TableBusinessSessionDO> mergedByTable = merged.stream()
                .collect(Collectors.toMap(TableBusinessSessionDO::getTableId, session -> session));
        // 主桌桌号以桌台当前值为准；会话行的 table_code 是建会话时的快照，换桌迁移后可能已过期
        Map<Long, String> currentCodes = tableList.stream()
                .collect(Collectors.toMap(TableDO::getId, TableDO::getTableCode));
        for (AppTableVO vo : result) {
            TableBusinessSessionDO session = mergedByTable.get(vo.getTableId());
            if (session == null) continue;
            TableBusinessSessionDO primary = primaryById.get(session.getMergedIntoId());
            if (primary == null || primary.getClosedTime() != null) continue;
            String primaryTableCode = currentCodes.get(primary.getTableId());
            if (primaryTableCode == null) continue;
            vo.setMergedIntoTableId(primary.getTableId());
            vo.setMergedIntoTableCode(primaryTableCode);
        }
    }

    private AppTableVO convert(TableDO table) {
        AppTableVO vo = new AppTableVO();
        vo.setShopId(table.getShopId());
        vo.setTableId(table.getId());
        vo.setTableCode(table.getTableCode());
        vo.setAreaName(table.getAreaName());
        vo.setStatus(table.getStatus());
        vo.setCurrentOrderId(table.getCurrentOrderId());
        vo.setOpenedTime(table.getOpenedTime());
        return vo;
    }

}

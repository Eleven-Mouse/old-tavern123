package co.yixiang.yshop.module.store.service.table;

import cn.hutool.core.util.IdUtil;
import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.infra.api.websocket.WebSocketSenderApi;
import co.yixiang.yshop.module.order.api.table.StoreOrderTableApi;
import co.yixiang.yshop.module.order.api.table.TableOrderStateApi;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import co.yixiang.yshop.module.store.api.tablet.TabletSyncApi;
import co.yixiang.yshop.module.store.controller.admin.table.vo.*;
import co.yixiang.yshop.module.store.convert.table.TableConvert;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableDO;
import co.yixiang.yshop.module.store.dal.dataobject.table.TableLogDO;
import co.yixiang.yshop.module.store.dal.mysql.table.TableLogMapper;
import co.yixiang.yshop.module.store.dal.mysql.table.TableMapper;
import co.yixiang.yshop.module.store.dal.mysql.table.TableSessionMapper;
import co.yixiang.yshop.module.store.dal.redis.table.TableStatusRedisDAO;
import co.yixiang.yshop.module.store.enums.TableActionEnum;
import co.yixiang.yshop.module.store.enums.TableStatusEnum;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.store.enums.ErrorCodeConstants.*;

/**
 * 桌台管理 Service 实现类
 *
 * @author yshop
 */
@Slf4j
@Service
@Validated
public class TableServiceImpl implements TableService {

    @Resource
    private TableMapper tableMapper;
    @Resource
    private TableSessionMapper tableSessionMapper;
    @Resource
    private TableLogMapper tableLogMapper;
    @Resource
    private TableStatusRedisDAO tableStatusRedisDAO;
    @Resource
    private StoreOrderTableApi storeOrderTableApi;
    @Resource
    private TableOrderStateApi tableOrderStateApi;
    @Resource
    private WebSocketSenderApi webSocketSenderApi;
    @Resource
    private TableRuntimeApi tableRuntimeApi;
    @Resource
    private TabletSyncApi tabletSyncApi;

    @Override
    public Long createTable(TableCreateReqVO createReqVO) {
        validateTableCodeUnique(createReqVO.getShopId(), createReqVO.getTableCode(), null);
        TableDO table = TableConvert.INSTANCE.convert(createReqVO);
        // 30 位：小程序码 scene="t=<qrToken>" 受微信 32 字符上限约束
        table.setQrToken(IdUtil.fastSimpleUUID().substring(0, 30));
        table.setStatus(TableStatusEnum.EMPTY.getValue());
        table.setSort(Optional.ofNullable(table.getSort()).orElse(0));
        tableMapper.insert(table);
        tableStatusRedisDAO.upsert(table.getShopId(), table);
        return table.getId();
    }

    @Override
    public void updateTable(TableUpdateReqVO updateReqVO) {
        TableDO exists = validateTableExists(updateReqVO.getId());
        if (exists.getCurrentOrderId() != null && !Objects.equals(exists.getShopId(), updateReqVO.getShopId())) {
            throw exception(TABLE_HAS_UNSETTLED_ORDER);
        }
        validateTableCodeUnique(updateReqVO.getShopId(), updateReqVO.getTableCode(), updateReqVO.getId());
        TableDO updateObj = TableConvert.INSTANCE.convert(updateReqVO);
        // 状态/关联订单/桌码不允许通过编辑接口修改，由开台/下单/操作接口维护
        TableDO update = TableDO.builder()
                .id(updateObj.getId())
                .shopId(updateObj.getShopId())
                .tableCode(updateObj.getTableCode())
                .areaName(updateObj.getAreaName())
                .sort(Optional.ofNullable(updateObj.getSort()).orElse(0))
                .remark(updateObj.getRemark())
                .build();
        tableMapper.updateById(update);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteTable(Long id) {
        tableRuntimeApi.lockTables(List.of(id));
        TableDO table = validateTableExists(id);
        if (table.getCurrentOrderId() != null || !tableOrderStateApi.activeOrders(id).isEmpty()) {
            throw exception(TABLE_HAS_UNSETTLED_ORDER);
        }
        closeSessions(id);
        tableMapper.deleteById(id);
        tableStatusRedisDAO.remove(table.getShopId(), id);
    }

    @Override
    public TableDO getTable(Long id) {
        return tableMapper.selectById(id);
    }

    @Override
    public PageResult<TableDO> getTablePage(TablePageReqVO pageReqVO) {
        return tableMapper.selectPage(pageReqVO);
    }

    @Override
    public List<TableDO> getTableList(Long shopId) {
        return tableMapper.selectListByShop(shopId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TableDO validateForOrder(Long tableId, Long shopId) {
        tableRuntimeApi.lockTables(List.of(tableId));
        TableDO table = tableMapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<TableDO>()
                .eq(TableDO::getId, tableId).last("FOR UPDATE"));
        if (table == null) throw exception(TABLE_NOT_EXISTS);
        if (shopId != null && !shopId.equals(table.getShopId())) {
            throw exception(TABLE_NOT_EXISTS);
        }
        if (Integer.valueOf(6).equals(table.getStatus())) throw new ServiceException(409, "桌台已结账，请先清台后重新点单");
        if (TableStatusEnum.EMPTY.getValue().equals(table.getStatus())) {
            // 空台自动开台
            table.setStatus(TableStatusEnum.OPENED.getValue());
            table.setOpenedTime(LocalDateTime.now());
            tableMapper.updateById(TableDO.builder()
                    .id(table.getId()).status(table.getStatus()).openedTime(table.getOpenedTime()).build());
            insertLog(table.getId(), TableActionEnum.OPEN.getValue(), null, null, "扫码自动开台");
            tableRuntimeApi.ensureBusinessSession(table.getId());
            notifyStatusChange(table);
        }
        return table;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void attachOrder(Long tableId, Long orderId) {
        TableDO table = validateTableExists(tableId);
        table.setStatus(TableStatusEnum.ORDERED.getValue());
        table.setCurrentOrderId(orderId);
        if (table.getOpenedTime() == null) {
            table.setOpenedTime(LocalDateTime.now());
        }
        tableMapper.updateById(TableDO.builder()
                .id(table.getId()).status(table.getStatus())
                .currentOrderId(orderId).openedTime(table.getOpenedTime()).build());
        notifyStatusChange(table);
    }

    @Override
    public void updateTableStatus(Long tableId, Integer status) {
        TableDO table = validateTableExists(tableId);
        table.setStatus(status);
        tableMapper.updateById(TableDO.builder().id(table.getId()).status(status).build());
        notifyStatusChange(table);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void settleOrder(Long tableId, Long orderId) {
        TableDO table = validateTableExists(tableId);
        if (!Objects.equals(table.getCurrentOrderId(), orderId)) {
            return;
        }
        tableMapper.updateById(TableDO.builder().id(tableId)
                .status(TableStatusEnum.EMPTY.getValue()).currentOrderId(null).openedTime(null).build());
        table.setStatus(TableStatusEnum.EMPTY.getValue());
        table.setCurrentOrderId(null);
        table.setOpenedTime(null);
        closeSessions(tableId);
        notifyStatusChange(table);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void operate(TableOperateReqVO reqVO) {
        List<Long> ids = new ArrayList<>();
        ids.add(reqVO.getTableId());
        if (reqVO.getFromTableId() != null) ids.add(reqVO.getFromTableId());
        tableRuntimeApi.lockTables(ids);
        TableActionEnum action = Arrays.stream(TableActionEnum.values())
                .filter(item -> item.getValue().equals(reqVO.getAction())).findFirst()
                .orElseThrow(() -> exception(TABLE_OPERATE_INVALID));
        switch (action) {
            case CHANGE:
            case MERGE:
            case SPLIT:
                throw new ServiceException(400, "旧桌台操作已停用，请使用当前桌台管理页面");
            case CLEAR:
                doClear(reqVO);
                break;
            default:
                throw exception(TABLE_OPERATE_INVALID);
        }
    }

    /**
     * 换桌：源桌订单整体迁到空目标桌
     */
    private void doChange(TableOperateReqVO reqVO) {
        TableDO target = validateTableExists(reqVO.getTableId());
        TableDO from = validateTableExists(reqVO.getFromTableId());
        if (!TableStatusEnum.EMPTY.getValue().equals(target.getStatus())) {
            throw exception(TABLE_TARGET_NOT_EMPTY);
        }
        // 迁移订单桌号快照
        if (from.getCurrentOrderId() != null) {
            storeOrderTableApi.updateTableInfo(from.getCurrentOrderId(), target.getId(), target.getTableCode());
        }
        // 目标桌承接源桌状态，源桌清空
        tableMapper.updateById(TableDO.builder().id(target.getId())
                .status(from.getStatus()).currentOrderId(from.getCurrentOrderId())
                .openedTime(from.getOpenedTime()).build());
        tableMapper.updateById(TableDO.builder().id(from.getId())
                .status(TableStatusEnum.EMPTY.getValue()).currentOrderId(null).openedTime(null).build());
        closeSessions(target.getId());
        closeSessions(from.getId());
        target.setStatus(from.getStatus());
        target.setCurrentOrderId(from.getCurrentOrderId());
        target.setOpenedTime(from.getOpenedTime());
        insertLog(target.getId(), TableActionEnum.CHANGE.getValue(), from.getId(), from.getCurrentOrderId(), reqVO.getReason());
        notifyStatusChange(target);
        from.setStatus(TableStatusEnum.EMPTY.getValue());
        from.setCurrentOrderId(null);
        notifyStatusChange(from);
    }

    /**
     * 并桌：源桌订单并入目标桌（订单各自保留，不合并金额），源桌清空
     */
    private void doMerge(TableOperateReqVO reqVO) {
        TableDO target = validateTableExists(reqVO.getTableId());
        TableDO from = validateTableExists(reqVO.getFromTableId());
        if (from.getCurrentOrderId() == null) {
            throw exception(TABLE_HAS_UNSETTLED_ORDER);
        }
        // 源桌订单挂到目标桌名下（订单记录保留）
        storeOrderTableApi.updateTableInfo(from.getCurrentOrderId(), target.getId(), target.getTableCode());
        tableMapper.updateById(TableDO.builder().id(from.getId())
                .status(TableStatusEnum.EMPTY.getValue()).currentOrderId(null).openedTime(null).build());
        closeSessions(target.getId());
        closeSessions(from.getId());
        insertLog(target.getId(), TableActionEnum.MERGE.getValue(), from.getId(), from.getCurrentOrderId(), reqVO.getReason());
        notifyStatusChange(target);
        from.setStatus(TableStatusEnum.EMPTY.getValue());
        from.setCurrentOrderId(null);
        notifyStatusChange(from);
    }

    /**
     * 分桌：把目标桌当前订单移到空源桌（并桌的逆操作）
     */
    private void doSplit(TableOperateReqVO reqVO) {
        TableDO target = validateTableExists(reqVO.getTableId());
        TableDO to = validateTableExists(reqVO.getFromTableId());
        if (!TableStatusEnum.EMPTY.getValue().equals(to.getStatus())) {
            throw exception(TABLE_TARGET_NOT_EMPTY);
        }
        if (target.getCurrentOrderId() == null) {
            throw exception(TABLE_HAS_UNSETTLED_ORDER);
        }
        storeOrderTableApi.updateTableInfo(target.getCurrentOrderId(), to.getId(), to.getTableCode());
        // 订单迁往源桌
        tableMapper.updateById(TableDO.builder().id(to.getId())
                .status(target.getStatus()).currentOrderId(target.getCurrentOrderId())
                .openedTime(target.getOpenedTime()).build());
        tableMapper.updateById(TableDO.builder().id(target.getId())
                .status(TableStatusEnum.EMPTY.getValue()).currentOrderId(null).openedTime(null).build());
        closeSessions(target.getId());
        closeSessions(to.getId());
        to.setStatus(target.getStatus());
        to.setCurrentOrderId(target.getCurrentOrderId());
        to.setOpenedTime(target.getOpenedTime());
        insertLog(to.getId(), TableActionEnum.SPLIT.getValue(), target.getId(), to.getCurrentOrderId(), reqVO.getReason());
        notifyStatusChange(to);
        target.setStatus(TableStatusEnum.EMPTY.getValue());
        target.setCurrentOrderId(null);
        notifyStatusChange(target);
    }

    /**
     * 清台：存在活动堂食订单时拒绝操作。
     */
    private void doClear(TableOperateReqVO reqVO) {
        TableDO table = validateTableExists(reqVO.getTableId());
        if (!tableOrderStateApi.activeOrders(table.getId()).isEmpty()) {
            throw new ServiceException(400, "桌台存在未结束订单，无法清台");
        }
        tableRuntimeApi.refresh(table.getId(), true);
        insertLog(table.getId(), TableActionEnum.CLEAR.getValue(), null, table.getCurrentOrderId(), reqVO.getReason());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String resetQrToken(Long tableId) {
        TableDO table = validateTableExists(tableId);
        String newToken = IdUtil.fastSimpleUUID().substring(0, 30);
        tableMapper.updateById(TableDO.builder().id(tableId).qrToken(newToken).build());
        closeSessions(tableId);
        insertLog(tableId, TableActionEnum.RESET_QR.getValue(), null, null, "重置桌码");
        table.setQrToken(newToken);
        return newToken;
    }

    @Override
    public void rebuildStatusCache(Long shopId) {
        Map<Long, TableDO> tables = getTableList(shopId).stream()
                .collect(Collectors.toMap(TableDO::getId, item -> item));
        tableStatusRedisDAO.rebuild(shopId, tables);
    }

    @Override
    public void rebuildAllStatusCache() {
        getTableList(null).stream()
                .map(TableDO::getShopId)
                .filter(Objects::nonNull)
                .distinct()
                .forEach(this::rebuildStatusCache);
    }

    private TableDO validateTableExists(Long id) {
        TableDO table = tableMapper.selectById(id);
        if (table == null) {
            throw exception(TABLE_NOT_EXISTS);
        }
        return table;
    }

    private void validateTableCodeUnique(Long shopId, String tableCode, Long excludeId) {
        TableDO exists = tableMapper.selectByShopIdAndTableCode(shopId, tableCode);
        if (exists != null && !exists.getId().equals(excludeId)) {
            throw exception(TABLE_CODE_DUPLICATE);
        }
    }

    private void insertLog(Long tableId, Integer action, Long fromTableId, Long orderId, String reason) {
        TableLogDO logDO = TableLogDO.builder()
                .tableId(tableId).action(action).fromTableId(fromTableId)
                .orderId(orderId).operatorId(SecurityFrameworkUtils.getLoginUserId())
                .reason(reason).build();
        tableLogMapper.insert(logDO);
    }

    private void closeSessions(Long tableId) {
        tableSessionMapper.closeActiveByTableId(tableId, LocalDateTime.now());
    }

    /**
     * 桌台状态变更：写实时缓存 + WebSocket 广播（缓存失败不阻断，广播失败同样降级）
     */
    private void notifyStatusChange(TableDO table) {
        tableStatusRedisDAO.upsert(table.getShopId(), table);
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("tableId", table.getId());
            data.put("tableCode", table.getTableCode());
            data.put("status", table.getStatus());
            data.put("orderId", table.getCurrentOrderId());
            data.put("openedTime", table.getOpenedTime());
            webSocketSenderApi.sendObject(UserTypeEnum.ADMIN.getValue(), "table-sync", data);
            tabletSyncApi.refresh(table.getShopId());
        } catch (Exception ex) {
            log.warn("[notifyStatusChange][桌台状态广播失败({})]", table.getId(), ex);
        }
    }

}

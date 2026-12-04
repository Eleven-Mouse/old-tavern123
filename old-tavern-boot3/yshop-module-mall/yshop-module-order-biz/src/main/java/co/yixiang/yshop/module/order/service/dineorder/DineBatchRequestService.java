package co.yixiang.yshop.module.order.service.dineorder;

import cn.hutool.crypto.digest.DigestUtil;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.app.dineorder.vo.DineOrderStateReqVO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorderstatus.StoreOrderStatusDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeorderstatus.StoreOrderStatusMapper;
import co.yixiang.yshop.module.store.api.table.TableRuntimeApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class DineBatchRequestService {
    private final StoreOrderMapper orders;
    private final StoreOrderStatusMapper logs;
    private final TableRuntimeApi tables;
    private final DineBatchService batches;
    private final ObjectMapper json;

    @Transactional(rollbackFor = Exception.class)
    public void advance(Long orderId, Long batchId, Long operator, DineOrderStateReqVO req) {
        if (req.getRequestId() == null || !req.getRequestId().matches("[A-Za-z0-9_-]{8,64}")
                || req.getExpectedVersion() == null || !List.of(20, 50).contains(req.getTargetState())) {
            throw new ServiceException(400, "批次操作参数不合法");
        }
        StoreOrderDO locator = orders.selectById(orderId);
        if (locator == null || locator.getTableId() == null) throw new ServiceException(404, "堂食订单不存在");
        tables.lockTables(List.of(locator.getTableId()));
        StoreOrderDO order = orders.selectOne(new LambdaQueryWrapper<StoreOrderDO>().eq(StoreOrderDO::getId, orderId).last("FOR UPDATE"));
        if (order == null || !Objects.equals(locator.getTableId(), order.getTableId())) throw new ServiceException(409, "订单已变化，请刷新后重试");
        String hash;
        try { hash = DigestUtil.sha256Hex(batchId + ":" + json.writeValueAsString(req)); }
        catch (Exception ex) { throw new IllegalStateException("批次请求序列化失败", ex); }
        StoreOrderStatusDO previous = logs.selectOne(new LambdaQueryWrapper<StoreOrderStatusDO>()
                .eq(StoreOrderStatusDO::getOid, orderId).eq(StoreOrderStatusDO::getChangeType, "DINE_BATCH_REQUEST")
                .eq(StoreOrderStatusDO::getChangeMessage, req.getRequestId()).last("FOR UPDATE"));
        if (previous != null) {
            if (!Objects.equals(previous.getOperatorId(), operator) || !Objects.equals(previous.getReason(), hash))
                throw new ServiceException(409, "请求编号已用于其他操作");
            return;
        }
        batches.advance(order, batchId, req.getTargetState(), req.getExpectedVersion(), operator, req.getReason());
        var log = new StoreOrderStatusDO(); log.setOid(orderId); log.setOperatorId(operator);
        log.setChangeType("DINE_BATCH_REQUEST"); log.setChangeMessage(req.getRequestId());
        log.setReason(hash); log.setChangeTime(LocalDateTime.now()); logs.insert(log);
    }
}

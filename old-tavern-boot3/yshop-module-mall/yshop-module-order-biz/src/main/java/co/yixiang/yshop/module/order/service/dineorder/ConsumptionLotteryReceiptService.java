package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.dal.dataobject.storeorder.DineOrderBatchDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.dataobject.storeordercartinfo.StoreOrderCartInfoDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.DineOrderBatchMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 只处理能可靠关联顾客和批次的订单；调用方持有桌台及订单锁。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ConsumptionLotteryReceiptService {
    private final DineOrderBatchMapper batches;
    private final StoreOrderCartInfoMapper items;
    private final ConsumptionLotterySnapshotService snapshots;

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void capture(StoreOrderDO order, BigDecimal received, LocalDateTime confirmedAt) {
        if (!DineBatchService.enabled(order)) return;
        try {
            var orderBatches = batches.selectList(new LambdaQueryWrapper<DineOrderBatchDO>()
                    .eq(DineOrderBatchDO::getOrderId, order.getId()));
            var orderItems = items.selectList(new LambdaQueryWrapper<StoreOrderCartInfoDO>()
                    .eq(StoreOrderCartInfoDO::getOid, order.getId()));
            snapshots.capture(order.getId(), received, confirmedAt, orderBatches, orderItems);
        } catch (RuntimeException error) {
            log.error("抽奖到账快照保存失败，订单编号：{}，错误类型：{}", order.getId(), error.getClass().getSimpleName());
            throw new co.yixiang.yshop.framework.common.exception.ServiceException(409,
                    "到账确认未完成；如顾客已付款，请勿再次收款，先核对商户到账并联系管理员处理");
        }
    }
}

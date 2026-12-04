package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.KitchenPrintTaskDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.KitchenPrintTaskMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.Set;

/** 后厨任务的领取和结果状态；提交打印不代表纸张已输出。 */
@Service
@RequiredArgsConstructor
public class KitchenPrintTaskService {
    private final KitchenPrintTaskMapper tasks;
    @org.springframework.beans.factory.annotation.Value("${yshop.kitchen-print.enabled:false}")
    private boolean enabled;
    private static final String PENDING = "PENDING", CLAIMED = "CLAIMED", UNKNOWN = "UNKNOWN";

    public record TaskSummary(Long id, Long orderId, Long batchId, Long originalTaskId,
                              String state, Long operatorId, String reason, LocalDateTime createTime,
                              LocalDateTime updateTime) {}

    @Transactional(rollbackFor = Exception.class)
    public PageResult<TaskSummary> page(PageParam page, String state) {
        if (state != null && !state.isBlank()
                && !Set.of(PENDING, CLAIMED, "SUBMITTED", UNKNOWN, "CANCELLED").contains(state)) {
            throw new ServiceException(400, "打印任务状态不合法");
        }
        expireClaims(LocalDateTime.now());
        var result = tasks.selectPage(page, new LambdaQueryWrapper<KitchenPrintTaskDO>()
                .eq(state != null && !state.isBlank(), KitchenPrintTaskDO::getState, state)
                .orderByDesc(KitchenPrintTaskDO::getId));
        return new PageResult<>(result.getList().stream().map(task -> new TaskSummary(task.getId(),
                task.getOrderId(), task.getBatchId(), task.getOriginalTaskId(), task.getState(),
                task.getOperatorId(), task.getReason(), task.getCreateTime(), task.getUpdateTime())).toList(), result.getTotal());
    }

    public KitchenPrintTaskDO get(Long id) { return tasks.selectById(id); }

    public Long createReprint(KitchenPrintTaskDO original, Long operator, String requestId, String reason, String snapshot) {
        var existing = tasks.selectOne(new LambdaQueryWrapper<KitchenPrintTaskDO>().eq(KitchenPrintTaskDO::getRequestId, requestId));
        if (existing != null) {
            if (!java.util.Objects.equals(existing.getOperatorId(), operator)
                    || !java.util.Objects.equals(existing.getOriginalTaskId(), original.getId())
                    || !java.util.Objects.equals(existing.getReason(), reason)) throw new ServiceException(409, "补打请求编号已用于其他操作");
            return existing.getId();
        }
        if (!Set.of("SUBMITTED", UNKNOWN).contains(original.getState())) throw new ServiceException(409, "请先核对原任务状态");
        if (tasks.selectCount(new LambdaQueryWrapper<KitchenPrintTaskDO>().eq(KitchenPrintTaskDO::getBatchId, original.getBatchId())
                .in(KitchenPrintTaskDO::getState, PENDING, CLAIMED)) > 0) throw new ServiceException(409, "该批次还有待处理打印任务");
        LocalDateTime now = LocalDateTime.now();
        var task = new KitchenPrintTaskDO(); task.setOrderId(original.getOrderId()); task.setBatchId(original.getBatchId());
        task.setOriginalTaskId(original.getId()); task.setRequestId(requestId); task.setReason(reason); task.setOperatorId(operator);
        task.setSnapshot(snapshot); task.setState(PENDING); task.setCreateTime(now); task.setUpdateTime(now); tasks.insert(task);
        return task.getId();
    }

    public void createFirst(Long orderId, Long batchId, String snapshot) {
        LocalDateTime now = LocalDateTime.now();
        KitchenPrintTaskDO task = new KitchenPrintTaskDO();
        task.setOrderId(orderId); task.setBatchId(batchId); task.setOriginalBatchId(batchId);
        task.setSnapshot(snapshot); task.setState(PENDING); task.setCreateTime(now); task.setUpdateTime(now);
        tasks.insert(task);
    }

    public void cancelBatch(Long batchId) {
        LocalDateTime now = LocalDateTime.now();
        tasks.update(null, new LambdaUpdateWrapper<KitchenPrintTaskDO>()
                .eq(KitchenPrintTaskDO::getBatchId, batchId).eq(KitchenPrintTaskDO::getState, PENDING)
                .set(KitchenPrintTaskDO::getState, "CANCELLED").set(KitchenPrintTaskDO::getUpdateTime, now));
        tasks.update(null, new LambdaUpdateWrapper<KitchenPrintTaskDO>()
                .eq(KitchenPrintTaskDO::getBatchId, batchId).eq(KitchenPrintTaskDO::getState, CLAIMED)
                .set(KitchenPrintTaskDO::getState, UNKNOWN).set(KitchenPrintTaskDO::getUpdateTime, now));
    }

    public void invalidateChanged(Long batchId, String currentSnapshot) {
        var active = tasks.selectList(new LambdaQueryWrapper<KitchenPrintTaskDO>()
                .eq(KitchenPrintTaskDO::getBatchId, batchId).in(KitchenPrintTaskDO::getState, PENDING, CLAIMED));
        for (var task : active) {
            if (!currentSnapshot.equals(task.getSnapshot())) {
                tasks.update(null, new LambdaUpdateWrapper<KitchenPrintTaskDO>()
                        .eq(KitchenPrintTaskDO::getId, task.getId()).in(KitchenPrintTaskDO::getState, PENDING, CLAIMED)
                        .set(KitchenPrintTaskDO::getState, UNKNOWN).set(KitchenPrintTaskDO::getUpdateTime, LocalDateTime.now()));
            }
        }
    }

    public void invalidateOrder(Long orderId) {
        if (!enabled || orderId == null) return;
        tasks.update(null, new LambdaUpdateWrapper<KitchenPrintTaskDO>()
                .eq(KitchenPrintTaskDO::getOrderId, orderId).in(KitchenPrintTaskDO::getState, PENDING, CLAIMED)
                .set(KitchenPrintTaskDO::getState, UNKNOWN).set(KitchenPrintTaskDO::getUpdateTime, LocalDateTime.now()));
    }

    public void invalidateBatch(Long batchId) {
        if (!enabled || batchId == null) return;
        tasks.update(null, new LambdaUpdateWrapper<KitchenPrintTaskDO>()
                .eq(KitchenPrintTaskDO::getBatchId, batchId).in(KitchenPrintTaskDO::getState, PENDING, CLAIMED)
                .set(KitchenPrintTaskDO::getState, UNKNOWN).set(KitchenPrintTaskDO::getUpdateTime, LocalDateTime.now()));
    }

    @Transactional(rollbackFor = Exception.class)
    public KitchenPrintTaskDO claim(Long owner) {
        LocalDateTime now = LocalDateTime.now();
        // 领取超时后无法判断是否已交给打印机，必须人工核对。
        expireClaims(now);
        KitchenPrintTaskDO task = tasks.selectOne(new LambdaQueryWrapper<KitchenPrintTaskDO>()
                .eq(KitchenPrintTaskDO::getState, PENDING).orderByAsc(KitchenPrintTaskDO::getId).last("LIMIT 1"));
        if (task == null) return null;
        String token = UUID.randomUUID().toString();
        int changed = tasks.update(null, new LambdaUpdateWrapper<KitchenPrintTaskDO>()
                .eq(KitchenPrintTaskDO::getId, task.getId()).eq(KitchenPrintTaskDO::getState, PENDING)
                .set(KitchenPrintTaskDO::getState, CLAIMED).set(KitchenPrintTaskDO::getClaimToken, token)
                .set(KitchenPrintTaskDO::getClaimOwner, owner).set(KitchenPrintTaskDO::getClaimedAt, now)
                .set(KitchenPrintTaskDO::getUpdateTime, now));
        if (changed != 1) return null;
        task.setState(CLAIMED); task.setClaimToken(token); task.setClaimOwner(owner); task.setClaimedAt(now);
        return task;
    }

    private void expireClaims(LocalDateTime now) {
        tasks.update(null, new LambdaUpdateWrapper<KitchenPrintTaskDO>()
                .eq(KitchenPrintTaskDO::getState, CLAIMED).lt(KitchenPrintTaskDO::getClaimedAt, now.minusMinutes(5))
                .set(KitchenPrintTaskDO::getState, UNKNOWN).set(KitchenPrintTaskDO::getUpdateTime, now));
    }

    @Transactional(rollbackFor = Exception.class)
    public void report(Long id, Long owner, String token, boolean submitted) {
        if (token == null || token.isBlank()) throw new ServiceException(400, "缺少领取凭据");
        int changed = tasks.update(null, new LambdaUpdateWrapper<KitchenPrintTaskDO>()
                .eq(KitchenPrintTaskDO::getId, id).eq(KitchenPrintTaskDO::getState, CLAIMED)
                .eq(KitchenPrintTaskDO::getClaimOwner, owner).eq(KitchenPrintTaskDO::getClaimToken, token)
                .set(KitchenPrintTaskDO::getState, submitted ? "SUBMITTED" : UNKNOWN)
                .set(KitchenPrintTaskDO::getUpdateTime, LocalDateTime.now()));
        if (changed != 1) throw new ServiceException(409, "任务已变化，请人工核对");
    }
}

package co.yixiang.yshop.module.store.service.reminder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.store.api.reminder.PaymentAssistanceReminderApi;
import co.yixiang.yshop.module.store.dal.dataobject.reminder.OperationReminderDO;
import co.yixiang.yshop.module.store.dal.mysql.reminder.OperationReminderMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class PaymentAssistanceReminderService implements PaymentAssistanceReminderApi {
    private static final String TYPE = "PAYMENT_ASSISTANCE";
    private final OperationReminderMapper reminders;

    @Override
    public List<Reminder> pending(Long shopId) {
        return reminders.selectList(new LambdaQueryWrapper<OperationReminderDO>()
                .eq(OperationReminderDO::getType, TYPE)
                .eq(shopId != null && shopId > 0, OperationReminderDO::getShopId, shopId)
                .in(OperationReminderDO::getStatus, List.of(0, 1))
                .orderByAsc(OperationReminderDO::getTriggerTime).orderByAsc(OperationReminderDO::getId))
                .stream().map(this::project).toList();
    }

    @Override
    public Reminder find(Long id) {
        var value = reminders.selectById(id);
        return value == null || !TYPE.equals(value.getType()) ? null : project(value);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void claim(Long id, Long shopId, Long orderId, Long staffId) {
        var value = reminders.selectOne(new LambdaQueryWrapper<OperationReminderDO>()
                .eq(OperationReminderDO::getId, id).eq(OperationReminderDO::getShopId, shopId)
                .eq(OperationReminderDO::getOrderId, orderId).eq(OperationReminderDO::getType, TYPE).last("FOR UPDATE"));
        if (value == null) throw new ServiceException(404, "呼叫不存在");
        if (!List.of(0, 1).contains(value.getStatus())) throw new ServiceException(409, "呼叫已处理或关闭，请刷新");
        if (value.getStatus() == 1 && value.getHandlerId() != null) {
            if (Objects.equals(staffId, value.getHandlerId())) return;
            throw new ServiceException(409, "已有同事接待，请刷新查看");
        }
        // 已关闭提醒重开时，存量写入可能保留旧 handler；状态0必须重新领取。
        int changed = reminders.update(null, new LambdaUpdateWrapper<OperationReminderDO>()
                .eq(OperationReminderDO::getId, id).eq(OperationReminderDO::getStatus, value.getStatus())
                .set(OperationReminderDO::getStatus, 1).set(OperationReminderDO::getHandlerId, staffId)
                .set(OperationReminderDO::getHandleTime, LocalDateTime.now())
                .set(OperationReminderDO::getHandleRemark, "服务员接待线下结账呼叫，不代表已收款"));
        if (changed != 1) throw new ServiceException(409, "呼叫已变化，请刷新");
    }

    private Reminder project(OperationReminderDO value) {
        return new Reminder(value.getId(), value.getShopId(), value.getOrderId(), value.getStatus(),
                value.getHandlerId(), value.getTriggerTime());
    }
}

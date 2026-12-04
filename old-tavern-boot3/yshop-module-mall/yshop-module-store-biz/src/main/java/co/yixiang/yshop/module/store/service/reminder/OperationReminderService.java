package co.yixiang.yshop.module.store.service.reminder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.store.api.reminder.OperationReminderApi;
import co.yixiang.yshop.module.store.controller.admin.reminder.OperationReminderHandleReqVO;
import co.yixiang.yshop.module.store.controller.admin.reminder.OperationReminderPageReqVO;
import co.yixiang.yshop.module.store.dal.dataobject.reminder.OperationReminderDO;
import co.yixiang.yshop.module.store.dal.mysql.reminder.OperationReminderMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class OperationReminderService implements OperationReminderApi {
    private static final int UNREAD = 0;
    private static final int READ = 1;
    private static final int HANDLED = 2;
    private static final int CLOSED = 3;
    private final OperationReminderMapper reminders;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean createOrReopen(Long shopId, Long orderId, String type, String title, String content) {
        String key = orderId + ":" + type;
        OperationReminderDO reminder = reminders.selectOne(OperationReminderDO::getReminderKey, key);
        if (reminder != null && reminder.getStatus() != CLOSED) return false;
        boolean created = reminder == null;
        if (reminder == null) {
            reminder = new OperationReminderDO();
            reminder.setShopId(shopId); reminder.setOrderId(orderId); reminder.setReminderKey(key); reminder.setType(type);
        }
        reminder.setTitle(title); reminder.setContent(content); reminder.setStatus(UNREAD); reminder.setTriggerTime(LocalDateTime.now());
        reminder.setHandlerId(null); reminder.setHandleRemark(null); reminder.setHandleTime(null);
        if (created) reminders.insert(reminder); else reminders.updateById(reminder);
        return true;
    }

    @Override
    public void closeByOrder(Long orderId, String type) {
        OperationReminderDO reminder = reminders.selectOne(OperationReminderDO::getReminderKey, orderId + ":" + type);
        if (reminder != null && reminder.getStatus() != CLOSED) {
            reminder.setStatus(CLOSED);
            reminders.updateById(reminder);
        }
    }

    public PageResult<OperationReminderDO> page(OperationReminderPageReqVO req) {
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        return reminders.selectPage(req, new LambdaQueryWrapper<OperationReminderDO>()
                .eq(shopId != null && shopId > 0, OperationReminderDO::getShopId, shopId)
                .eq(req.getStatus() != null, OperationReminderDO::getStatus, req.getStatus())
                .eq(req.getType() != null && !req.getType().isBlank(), OperationReminderDO::getType, req.getType())
                .orderByAsc(OperationReminderDO::getStatus).orderByDesc(OperationReminderDO::getTriggerTime));
    }

    public long unreadCount() {
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        return reminders.selectCount(new LambdaQueryWrapper<OperationReminderDO>()
                .eq(shopId != null && shopId > 0, OperationReminderDO::getShopId, shopId)
                .eq(OperationReminderDO::getStatus, UNREAD));
    }

    public void read(Long id) { updateStatus(id, READ, null); }

    public void handle(Long id, OperationReminderHandleReqVO req) {
        OperationReminderDO reminder = scoped(id);
        if (reminder.getStatus() == CLOSED) throw new ServiceException(400, "提醒已自动关闭");
        reminder.setStatus(HANDLED); reminder.setHandlerId(SecurityFrameworkUtils.getLoginUserId());
        reminder.setHandleRemark(req.getRemark().trim()); reminder.setHandleTime(LocalDateTime.now());
        reminders.updateById(reminder);
    }

    private void updateStatus(Long id, int status, String ignored) {
        OperationReminderDO reminder = scoped(id);
        if (reminder.getStatus() == UNREAD) { reminder.setStatus(status); reminders.updateById(reminder); }
    }

    private OperationReminderDO scoped(Long id) {
        OperationReminderDO reminder = reminders.selectById(id);
        if (reminder == null) throw new ServiceException(404, "提醒不存在");
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        if (shopId != null && shopId > 0 && !shopId.equals(reminder.getShopId())) throw new ServiceException(403, "不能处理其他门店的提醒");
        return reminder;
    }
}

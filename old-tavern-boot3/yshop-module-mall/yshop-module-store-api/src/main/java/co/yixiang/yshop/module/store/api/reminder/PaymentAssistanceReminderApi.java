package co.yixiang.yshop.module.store.api.reminder;

import java.time.LocalDateTime;
import java.util.List;

/** 员工接待使用的持久呼叫，不改变原运营提醒接口。 */
public interface PaymentAssistanceReminderApi {
    List<Reminder> pending(Long shopId);
    Reminder find(Long id);
    void claim(Long id, Long shopId, Long orderId, Long staffId);
    record Reminder(Long id, Long shopId, Long orderId, Integer status, Long handlerId,
                    LocalDateTime triggerTime) {}
}

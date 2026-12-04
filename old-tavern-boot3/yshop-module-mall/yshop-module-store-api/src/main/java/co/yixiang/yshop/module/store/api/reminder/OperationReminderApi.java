package co.yixiang.yshop.module.store.api.reminder;

/** 堂食业务提醒的跨模块写入入口。 */
public interface OperationReminderApi {
    boolean createOrReopen(Long shopId, Long orderId, String type, String title, String content);
    void closeByOrder(Long orderId, String type);
}

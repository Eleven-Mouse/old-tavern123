package co.yixiang.yshop.module.store.api.setting;

/** 提供给订单等模块读取的门店运营开关。 */
public interface StoreOperationSettingApi {
    boolean isOrderReminderEnabled(Long shopId);
}

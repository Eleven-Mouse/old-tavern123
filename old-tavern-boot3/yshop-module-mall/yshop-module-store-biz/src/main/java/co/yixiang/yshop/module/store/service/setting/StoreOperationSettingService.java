package co.yixiang.yshop.module.store.service.setting;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.store.controller.admin.setting.StoreOperationSettingSaveReqVO;
import co.yixiang.yshop.module.store.api.setting.StoreOperationSettingApi;
import co.yixiang.yshop.module.store.dal.dataobject.setting.StoreOperationSettingDO;
import co.yixiang.yshop.module.store.dal.mysql.setting.StoreOperationSettingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class StoreOperationSettingService implements StoreOperationSettingApi {
    private final StoreOperationSettingMapper settings;

    public StoreOperationSettingDO get(Long shopId) {
        checkShop(shopId);
        StoreOperationSettingDO setting = settings.selectOne(StoreOperationSettingDO::getShopId, shopId);
        if (setting != null) return setting;
        StoreOperationSettingDO defaults = new StoreOperationSettingDO();
        defaults.setShopId(shopId);
        defaults.setOpeningTime("10:00");
        defaults.setClosingTime("22:00");
        defaults.setOrderReminderEnabled(true);
        defaults.setBackupReminderEnabled(true);
        defaults.setCurrencyUnit("CNY");
        defaults.setPopupNotificationEnabled(true);
        defaults.setSmsNotificationEnabled(false);
        defaults.setWechatNotificationEnabled(false);
        return defaults;
    }

    @Override
    public boolean isOrderReminderEnabled(Long shopId) {
        StoreOperationSettingDO setting = settings.selectOne(StoreOperationSettingDO::getShopId, shopId);
        return setting == null || Boolean.TRUE.equals(setting.getOrderReminderEnabled());
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(StoreOperationSettingSaveReqVO req) {
        checkShop(req.getShopId());
        StoreOperationSettingDO setting = settings.selectOne(StoreOperationSettingDO::getShopId, req.getShopId());
        if (setting == null) {
            setting = new StoreOperationSettingDO();
            setting.setShopId(req.getShopId());
        }
        setting.setOpeningTime(req.getOpeningTime());
        setting.setClosingTime(req.getClosingTime());
        setting.setOrderReminderEnabled(req.getOrderReminderEnabled());
        setting.setBackupReminderEnabled(req.getBackupReminderEnabled());
        setting.setCurrencyUnit(req.getCurrencyUnit());
        setting.setPopupNotificationEnabled(req.getPopupNotificationEnabled());
        setting.setSmsNotificationEnabled(req.getSmsNotificationEnabled());
        setting.setWechatNotificationEnabled(req.getWechatNotificationEnabled());
        if (setting.getId() == null) settings.insert(setting); else settings.updateById(setting);
    }

    private void checkShop(Long shopId) {
        Long allowed = SecurityFrameworkUtils.getLoginUser().getShopId();
        if (allowed != null && allowed > 0 && !allowed.equals(shopId)) throw new ServiceException(403, "不能管理其他门店的运营设置");
    }
}

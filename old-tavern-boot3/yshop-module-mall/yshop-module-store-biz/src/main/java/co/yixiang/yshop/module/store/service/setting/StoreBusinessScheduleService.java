package co.yixiang.yshop.module.store.service.setting;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.util.object.BeanUtils;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import co.yixiang.yshop.module.store.api.setting.StoreBusinessDayApi;
import co.yixiang.yshop.module.store.controller.admin.setting.StoreBusinessScheduleVO;
import co.yixiang.yshop.module.store.dal.dataobject.setting.StoreBusinessDaySettingDO;
import co.yixiang.yshop.module.store.dal.mysql.setting.StoreBusinessDaySettingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class StoreBusinessScheduleService implements StoreBusinessDayApi {
    private final StoreOperationSettingService operationSettings;
    private final StoreBusinessDaySettingMapper businessDays;

    @Transactional(readOnly = true)
    public StoreBusinessScheduleVO get(Long shopId) {
        requireShop(shopId);
        var result = BeanUtils.toBean(operationSettings.get(shopId), StoreBusinessScheduleVO.class);
        result.setBusinessDayStart(getRule(shopId).startTime());
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(StoreBusinessScheduleVO req) {
        requireShop(req.getShopId());
        if (!BusinessDayRule.DEFAULT_START_TIME.equals(req.getBusinessDayStart()))
            throw new ServiceException(400, "营业日统一以06:00切分，不能修改分界");
        var rule = new BusinessDayRule(req.getBusinessDayStart());
        operationSettings.save(req);
        var setting = businessDays.selectOne(StoreBusinessDaySettingDO::getShopId, req.getShopId());
        if (setting == null) {
            setting = new StoreBusinessDaySettingDO(); setting.setShopId(req.getShopId());
        }
        setting.setBusinessDayStart(rule.startTime());
        if (setting.getId() == null) businessDays.insert(setting); else businessDays.updateById(setting);
    }

    @Override
    public BusinessDayRule getRule(Long shopId) {
        if (shopId == null || shopId <= 0) throw new IllegalArgumentException("请选择有效门店");
        return new BusinessDayRule(BusinessDayRule.DEFAULT_START_TIME);
    }

    private void requireShop(Long shopId) {
        var user = SecurityFrameworkUtils.getLoginUser();
        if (user == null || !UserTypeEnum.ADMIN.getValue().equals(user.getUserType())) throw new ServiceException(403, "仅员工可管理营业设置");
        if (shopId == null || shopId <= 0) throw new ServiceException(400, "请选择有效门店");
        Long allowed = user.getShopId();
        if (allowed != null && allowed > 0 && !allowed.equals(shopId)) throw new ServiceException(403, "不能管理其他门店的营业设置");
    }
}

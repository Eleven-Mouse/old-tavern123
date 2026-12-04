package co.yixiang.yshop.module.store.api.setting;

/** 统计模块按门店读取营业日规则，不依赖门店业务实现。 */
public interface StoreBusinessDayApi {
    BusinessDayRule getRule(Long shopId);
}

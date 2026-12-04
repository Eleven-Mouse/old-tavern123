package co.yixiang.yshop.module.store.api.storeshop;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.store.dal.dataobject.storeshop.StoreShopDO;
import co.yixiang.yshop.module.store.dal.mysql.storeshop.StoreShopMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StoreShopApiImpl implements StoreShopApi {
    private final StoreShopMapper shops;

    @Override
    public Long requireSingleShopId() {
        StoreShopDO shop = shops.selectOne(new LambdaQueryWrapper<StoreShopDO>()
                .orderByAsc(StoreShopDO::getId).last("LIMIT 1"));
        if (shop == null) throw new ServiceException(400, "尚未配置店铺，请先在后台维护店铺");
        return shop.getId();
    }
}

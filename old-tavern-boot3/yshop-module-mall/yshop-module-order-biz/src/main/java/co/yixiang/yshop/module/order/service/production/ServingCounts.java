package co.yixiang.yshop.module.order.service.production;

import co.yixiang.yshop.framework.common.exception.ServiceException;

/** 单个有效商品明细的上桌数量校验；未知历史数量必须先人工核对。 */
public record ServingCounts(int ready, int served) {
    public ServingCounts {
        if (ready < 0 || served < 0 || served > ready) {
            throw new ServiceException(409, "上桌数量待核对，请联系管理员");
        }
    }

    public static ServingCounts of(int ready, Integer served) {
        if (served == null) {
            throw new ServiceException(409, "上桌数量待核对，请联系管理员");
        }
        return new ServingCounts(ready, served);
    }

    public int waiting() {
        return ready - served;
    }

    public ServingCounts serve(int quantity) {
        if (quantity <= 0 || quantity > waiting()) {
            throw new ServiceException(409, "待上桌数量不足，请刷新后重试");
        }
        return new ServingCounts(ready, served + quantity);
    }
}

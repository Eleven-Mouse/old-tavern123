package co.yixiang.yshop.module.order.service.production;

import co.yixiang.yshop.framework.common.exception.ServiceException;

public record ProductionCounts(int pending, int making, int ready) {
    public static ProductionCounts of(int total, int making, int ready) {
        int completed = Math.min(Math.max(0, total), Math.max(0, ready));
        int started = Math.min(Math.max(0, total) - completed, Math.max(0, making));
        return new ProductionCounts(Math.max(0, total) - completed - started, started, completed);
    }

    public ProductionCounts move(String action, int quantity) {
        if (quantity <= 0) throw new ServiceException(400, "制作数量必须大于零");
        if ("START".equals(action) && quantity <= pending) {
            return new ProductionCounts(pending - quantity, making + quantity, ready);
        }
        if ("READY".equals(action) && quantity <= making) {
            return new ProductionCounts(pending, making - quantity, ready + quantity);
        }
        throw new ServiceException(409, "可操作数量不足，请刷新后重试");
    }
}


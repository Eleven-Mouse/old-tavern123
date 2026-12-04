package co.yixiang.yshop.module.store.api.tablet;

/** 仅含诊断关联编号与服务端时间，不承载身份或业务明细。 */
public record OrderTimingTrace(String traceId, Long orderId, Long tableId, Long batchId,
                               long committedAt, long sentAt) {
    public static final String HEADER = "X-Order-Timing-Id";
    public static final String ATTRIBUTE = "orderTimingTrace";

    public OrderTimingTrace committed() {
        return new OrderTimingTrace(traceId, orderId, tableId, batchId, System.currentTimeMillis(), 0);
    }

    public OrderTimingTrace sending() {
        return new OrderTimingTrace(traceId, orderId, tableId, batchId, committedAt, System.currentTimeMillis());
    }
}

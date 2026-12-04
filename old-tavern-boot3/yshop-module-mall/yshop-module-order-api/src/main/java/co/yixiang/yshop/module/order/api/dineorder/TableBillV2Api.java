package co.yixiang.yshop.module.order.api.dineorder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 主订单和点单批次分别表达；调用方负责资源鉴权。 */
public interface TableBillV2Api {
    Bill getCurrentBill(Long tableId);

    /** 按桌台令牌只读出账（含点单批次）：活跃会话返回当前账单，结账清台后的原令牌返回最近一次已结束会话的账单；令牌无效抛业务异常。 */
    Bill getBillForToken(Long tableId, String token);
    record Bill(TableBillApi.Bill bill, List<Batch> batches) {}
    record Batch(Long batchId, int batchNo, String orderNo, int state, String remark,
                 LocalDateTime createTime, BigDecimal originalAmount, BigDecimal payableAmount,
                 List<TableBillApi.Item> items, List<TableBillApi.Item> submittedItems) {}
}

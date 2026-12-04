package co.yixiang.yshop.module.order.api.dineorder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 仅提供脱敏账单；调用方负责顾客、员工或设备的资源权限校验。 */
public interface TableBillApi {
    Bill getCurrentBill(Long tableId);

    /** 按桌台令牌只读出账：活跃会话返回当前账单，结账清台后的原令牌返回最近一次已结束会话的账单；令牌无效抛业务异常。 */
    Bill getBillForToken(Long tableId, String token);
    record Bill(Long tableId, String tableCode, List<Order> orders, int quantity,
                BigDecimal originalAmount, BigDecimal discountAmount, BigDecimal paidAmount,
                BigDecimal unpaidAmount, BigDecimal onlinePendingAmount) {}
    record Order(String orderNo, Integer state, boolean paid, boolean onlinePending,
                 LocalDateTime createTime, String remark, BigDecimal originalAmount,
                 BigDecimal discountAmount, BigDecimal payableAmount, List<Item> items) {}
    record Item(Long id, String title, String spec, int number, BigDecimal unitPrice,
                BigDecimal lineAmount, String image, String remark) {}
}

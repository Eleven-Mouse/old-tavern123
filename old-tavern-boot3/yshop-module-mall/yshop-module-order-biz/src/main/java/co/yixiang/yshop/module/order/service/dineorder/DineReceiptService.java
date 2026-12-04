package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.*;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.DineReceiptMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DineReceiptService {
    private final DineReceiptMapper mapper;

    @Transactional(readOnly = true)
    public DineReceiptPageRespVO page(DineReceiptQueryVO q) {
        Long shopId = SecurityFrameworkUtils.getLoginUser().getShopId();
        DineReceiptSummaryVO summary = mapper.selectSummary(q, shopId);
        List<DineReceiptRespVO> rows = mapper.selectRows(q, shopId, true, (q.getPageNo() - 1) * q.getPageSize());
        label(rows);
        return new DineReceiptPageRespVO(rows, summary.getCount(), summary);
    }

    public List<DineReceiptRespVO> export(DineReceiptQueryVO q) {
        List<DineReceiptRespVO> rows = mapper.selectRows(q, SecurityFrameworkUtils.getLoginUser().getShopId(), false, 0);
        label(rows);
        return rows;
    }

    private void label(List<DineReceiptRespVO> rows) {
        rows.forEach(row -> row.setPayTypeLabel(switch (row.getPayType()) {
            case "offline" -> "线下支付";
            case "weixin" -> "微信支付";
            case "alipay" -> "支付宝支付";
            default -> "未知";
        }));
    }
}

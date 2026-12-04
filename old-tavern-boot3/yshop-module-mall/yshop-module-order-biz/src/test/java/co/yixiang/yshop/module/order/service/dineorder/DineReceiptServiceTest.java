package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.*;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.DineReceiptMapper;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class DineReceiptServiceTest {
    @Test
    void pageAndExport_shouldAlwaysUseLoggedInShop() {
        DineReceiptMapper mapper = mock(DineReceiptMapper.class);
        DineReceiptService service = new DineReceiptService(mapper);
        DineReceiptQueryVO query = new DineReceiptQueryVO();
        query.setPageNo(2); query.setPageSize(10);
        DineReceiptSummaryVO summary = new DineReceiptSummaryVO();
        summary.setCount(15L); summary.setAmount(new BigDecimal("150.00"));
        DineReceiptRespVO row = new DineReceiptRespVO(); row.setPayType("offline");
        when(mapper.selectSummary(query, 7L)).thenReturn(summary);
        when(mapper.selectRows(query, 7L, true, 10)).thenReturn(List.of(row));
        when(mapper.selectRows(query, 7L, false, 0)).thenReturn(List.of(row));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(new LoginUser().setShopId(7L));
            assertEquals(15L, service.page(query).getTotal());
            assertEquals("线下支付", service.export(query).get(0).getPayTypeLabel());
        }
        verify(mapper).selectRows(query, 7L, true, 10);
        verify(mapper).selectRows(query, 7L, false, 0);
    }
}

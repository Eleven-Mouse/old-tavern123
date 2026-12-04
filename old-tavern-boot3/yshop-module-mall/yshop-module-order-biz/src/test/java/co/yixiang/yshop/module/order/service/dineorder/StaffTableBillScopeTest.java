package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.order.api.dineorder.TableBillApi;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffTableBillScopeTest {
    final StaffDineOrderAccessService access = mock(StaffDineOrderAccessService.class);
    final StoreOrderMapper orders = mock(StoreOrderMapper.class);
    final StaffTableBillScope scope = new StaffTableBillScope(access, orders);
    private BigDecimal money(int value) { return BigDecimal.valueOf(value); }
    private TableBillApi.Bill bill() {
        var own = new TableBillApi.Order("own",20,false,false,null,"本人备注",money(100),money(10),money(90),
                List.of(new TableBillApi.Item(1L,"本人饮品","",2,money(50),money(100),"","")));
        var other = new TableBillApi.Order("other",70,true,false,null,"他人备注",money(200),money(20),money(180),
                List.of(new TableBillApi.Item(2L,"他人饮品","",1,money(200),money(200),"","")));
        return new TableBillApi.Bill(5L,"A05",List.of(own,other),3,money(300),money(30),money(180),money(90),money(0));
    }
    @BeforeEach void login() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new LoginUser().setId(3L).setUserType(2),"", AuthorityUtils.NO_AUTHORITIES));
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    @Test void personalBillRecalculatesAllTotalsAndExcludesOtherPersonsItemsAndRemarks() {
        when(orders.selectList(any(Wrapper.class))).thenReturn(List.of(StoreOrderDO.builder().orderId("own").build()));
        var result = scope.filter(bill());
        assertEquals(List.of("own"), result.orders().stream().map(TableBillApi.Order::orderNo).toList());
        assertEquals(2,result.quantity()); assertEquals(money(100),result.originalAmount());
        assertEquals(money(10),result.discountAmount()); assertEquals(money(90),result.unpaidAmount());
        assertEquals(BigDecimal.ZERO,result.paidAmount());
    }
    @Test void emptyPersonalScopeDoesNotExposeGlobalTotals() {
        when(orders.selectList(any(Wrapper.class))).thenReturn(List.of());
        var result=scope.filter(bill());
        assertTrue(result.orders().isEmpty()); assertEquals(0,result.quantity());
        assertEquals(BigDecimal.ZERO,result.originalAmount()); assertEquals(BigDecimal.ZERO,result.paidAmount());
    }
    @Test void explicitAllScopeKeepsOriginalBill() {
        when(access.canReadAll()).thenReturn(true);
        var source=bill(); assertSame(source,scope.filter(source)); verifyNoInteractions(orders);
    }
}

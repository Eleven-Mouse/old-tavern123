package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.order.controller.app.staff.vo.StaffWorkbenchPageReqVO;
import co.yixiang.yshop.module.order.controller.app.staff.vo.StaffWorkbenchPageReqVO.View;
import co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.store.api.table.TableLookupApi;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import jakarta.validation.Validation;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffWorkbenchServiceTest {
    private JdbcTemplate sql;
    private StoreOrderMapper orders;
    private StaffWorkbenchService service;
    private final DineOrderService dine = mock(DineOrderService.class);

    @BeforeEach void setup() throws Exception {
        var database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:workbench-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        sql = new JdbcTemplate(database);
        var configuration = new MybatisConfiguration();
        var pagination = new MybatisPlusInterceptor();
        pagination.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));
        configuration.addInterceptor(pagination);
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(database); factory.setConfiguration(configuration);
        var sessions = factory.getObject();
        configuration.addMapper(StoreOrderMapper.class);
        orders = new SqlSessionTemplate(sessions).getMapper(StoreOrderMapper.class);
        var columns = new StringBuilder("id bigint PRIMARY KEY");
        for (var field : TableInfoHelper.getTableInfo(StoreOrderDO.class).getFieldList()) {
            Class<?> type = field.getPropertyType();
            String ddl = type == BigDecimal.class ? "decimal(18,2)" : type == LocalDateTime.class ? "timestamp"
                    : type == Long.class ? "bigint" : type == Integer.class || type == Boolean.class ? "int" : "varchar(4096)";
            columns.append(", ").append(field.getColumn()).append(" ").append(ddl);
            if (field.getProperty().equals("deleted")) columns.append(" DEFAULT 0");
        }
        sql.execute("CREATE TABLE yshop_store_order (" + columns + ")");
        var access = new StaffDineOrderAccessService(orders, mock(TableLookupApi.class));
        org.springframework.test.util.ReflectionTestUtils.setField(access, "permissions", mock(co.yixiang.yshop.module.system.api.permission.PermissionApi.class));
        service = new StaffWorkbenchService(orders, access, dine);
        login(UserTypeEnum.ADMIN.getValue(), 1L);
    }

    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }

    private void login(Integer type, Long shop) {
        var user = new LoginUser().setId(3L).setUserType(type).setShopId(shop);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", AuthorityUtils.NO_AUTHORITIES));
    }

    private void insert(long id, LocalDateTime created, int state, long staff, long shop) {
        sql.update("INSERT INTO yshop_store_order (id,order_id,table_id,table_code,server_id,shop_id,dine_type,order_state,create_time,total_price,paid,payable_amount,pay_price) VALUES (?,?,5,'A05',?,?,1,?,?,100,?,80,80)",
                id, "1980000000000000" + id, staff, shop, state, created, state == 70 ? 1 : 0);
    }

    private StaffWorkbenchPageReqVO req(View view, int page) {
        var req = new StaffWorkbenchPageReqVO(); req.setView(view); req.setPageNo(page); req.setPageSize(1); return req;
    }

    @Test void todayUsesSixOClockHalfOpenBoundaryIncludingEarlyMorning() {
        var boundary = LocalDateTime.of(2026, 10, 21, 6, 0);
        insert(1, boundary.minusSeconds(1), 20, 3, 1);
        insert(2, boundary, 20, 3, 1);
        insert(3, boundary.plusDays(1).minusSeconds(1), 20, 3, 1);
        insert(4, boundary.plusDays(1), 20, 3, 1);
        assertEquals(List.of(2L, 3L), orders.selectList(service.query(View.TODAY, boundary)
                .orderByAsc(StoreOrderDO::getId)).stream().map(StoreOrderDO::getId).toList());
        assertEquals(List.of(1L), orders.selectList(service.query(View.TODAY, boundary.minusSeconds(1)))
                .stream().map(StoreOrderDO::getId).toList());
    }

    @Test void pendingAndSettledIncludeHistoryAndExcludeOtherStaffShopCancelledAndNonDine() {
        var old = LocalDateTime.now(ZoneId.of("Asia/Shanghai")).minusDays(4);
        for (int i = 1; i <= 6; i++) insert(i, old, i * 10, 3, 1);
        insert(7, old, 70, 3, 1); insert(8, old, -10, 3, 1);
        insert(9, old, 20, 4, 1); insert(10, old, 20, 3, 2);
        insert(11, old, 20, 3, 1); sql.update("UPDATE yshop_store_order SET dine_type=0 WHERE id=11");
        insert(12, old, 20, 3, 1); sql.update("UPDATE yshop_store_order SET deleted=1 WHERE id=12");
        var summary = service.summary();
        assertEquals(0L, summary.get("todayOrderCount"));
        assertEquals(6L, summary.get("pendingOrderCount"));
        assertEquals(1L, summary.get("settledOrderCount"));
        assertEquals(6L, service.page(req(View.PENDING, 1)).getTotal());
        assertEquals(7L, service.page(req(View.SETTLED, 1)).getList().get(0).orderId());
    }

    @Test void paginationIsStableForSameCreationTimeAndPaidAmountUsesSnapshot() {
        var old = LocalDateTime.of(2026, 10, 1, 12, 0);
        insert(1, old, 70, 3, 1); insert(2, old, 70, 3, 1);
        sql.update("UPDATE yshop_store_order SET payable_amount=12.34,total_price=999 WHERE id=2");
        var first = service.page(req(View.SETTLED, 1));
        var second = service.page(req(View.SETTLED, 2));
        assertEquals(2L, first.getTotal()); assertEquals(2L, first.getList().get(0).orderId());
        assertEquals(1L, second.getList().get(0).orderId());
        assertEquals(new BigDecimal("12.34"), first.getList().get(0).payableAmount());
        assertEquals("2026-10-01 12:00:00", first.getList().get(0).createTime());
    }

    @Test void historyDetailReadsOrderIdAndCannotReadColleaguesOrOtherShopsOrders() {
        var old = LocalDateTime.of(2026, 10, 1, 12, 0);
        insert(1, old, 70, 3, 1); insert(2, old, 70, 4, 1); insert(3, old, 70, 3, 2);
        when(dine.getStaffSnapshot(1L)).thenReturn(Map.of("orderId", 1L, "items", List.of()));
        assertEquals(1L, service.detail(1L).get("orderId"));
        assertEquals(403, assertThrows(ServiceException.class, () -> service.detail(2L)).getCode());
        assertEquals(403, assertThrows(ServiceException.class, () -> service.detail(3L)).getCode());
        verify(dine).getStaffSnapshot(1L); verifyNoMoreInteractions(dine);
    }

    @Test void anonymousAndMemberCannotQueryWorkbench() {
        SecurityContextHolder.clearContext();
        assertThrows(ServiceException.class, service::summary);
        login(UserTypeEnum.MEMBER.getValue(), 1L);
        assertThrows(ServiceException.class, () -> service.page(req(View.TODAY, 1)));
    }

    @Test void paginationAndViewAreValidated() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var req = req(View.TODAY, 0); req.setPageSize(-1); req.setView(null);
            assertEquals(3, factory.getValidator().validate(req).size());
        }
    }
}

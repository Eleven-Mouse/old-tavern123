package co.yixiang.yshop.module.order.service.attribution;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.member.api.user.MemberUserApi;
import co.yixiang.yshop.module.member.api.user.dto.MemberUserRespDTO;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import co.yixiang.yshop.module.system.api.user.dto.AdminUserRespDTO;
import co.yixiang.yshop.module.order.controller.admin.attribution.*;
import co.yixiang.yshop.module.order.dal.dataobject.attribution.*;
import co.yixiang.yshop.module.order.dal.mysql.attribution.*;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.accounting.StaffShopScope;
import co.yixiang.yshop.module.store.api.storeshop.StoreShopApi;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerAttributionTest {
    private JdbcTemplate sql;
    private CustomerAttributionService service;
    private AttributionReportService reports;
    private final LocalDate today = LocalDate.now();
    private final LocalDateTime orderTime = today.atTime(18,0);

    @BeforeEach void setup() throws Exception {
        var ds = new JdbcDataSource(); ds.setURL("jdbc:h2:mem:attribution-"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1"); sql=new JdbcTemplate(ds);
        var config=new MybatisConfiguration();var factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(config);
        var sf=factory.getObject();for(var type:List.of(CustomerInvitationMapper.class,CustomerAttributionMapper.class,CustomerOrderAttributionMapper.class,CustomerAttributionQueryMapper.class,StoreOrderMapper.class))config.addMapper(type);
        for(var type:List.of(CustomerInvitationDO.class,CustomerAttributionDO.class,CustomerOrderAttributionDO.class))createTable(type);
        sql.execute("CREATE UNIQUE INDEX owner_unique ON yshop_customer_attribution(member_id)");
        sql.execute("CREATE UNIQUE INDEX invite_unique ON yshop_customer_invitation(token_hash)");
        sql.execute("CREATE UNIQUE INDEX fact_unique ON yshop_customer_order_attribution(order_id)");
        createTable(co.yixiang.yshop.module.order.dal.dataobject.storeorder.StoreOrderDO.class);
        sql.execute("CREATE TABLE yshop_dine_order_batch(id bigint PRIMARY KEY,order_id bigint,member_id bigint,payable_amount decimal(18,2),attribution_id bigint,attribution_employee_id bigint,operator_id bigint,business_date date)");
        for(String setting:List.of("dine_type=1","paid=0","order_state=20","refund_status=0","is_system_del=0")){String[] pair=setting.split("=");sql.execute("ALTER TABLE yshop_store_order ALTER COLUMN "+pair[0]+" SET DEFAULT "+pair[1]);}
        var session=new SqlSessionTemplate(sf);var members=mock(MemberUserApi.class);var employees=mock(AdminUserApi.class);
        when(members.getUser(anyLong())).thenAnswer(a->{var m=new MemberUserRespDTO();m.setId(a.getArgument(0));m.setStatus(0);return m;});
        when(employees.getUser(anyLong())).thenAnswer(a->{var e=new AdminUserRespDTO();e.setId(a.getArgument(0));e.setNickname("员工"+a.getArgument(0));e.setStatus(0);return e;});
        var target=new CustomerAttributionService(session.getMapper(CustomerInvitationMapper.class),session.getMapper(CustomerAttributionMapper.class),session.getMapper(CustomerOrderAttributionMapper.class),session.getMapper(CustomerAttributionQueryMapper.class),session.getMapper(StoreOrderMapper.class),members,mock(co.yixiang.yshop.module.member.api.benefit.MemberPointApi.class),employees,new StaffShopScope(mock(StoreShopApi.class)));
        var tx=new DataSourceTransactionManager(ds);var proxy=new ProxyFactory(target);proxy.setProxyTargetClass(true);proxy.addAdvice(new TransactionInterceptor(tx,new AnnotationTransactionAttributeSource()));service=(CustomerAttributionService)proxy.getProxy();
        reports=new AttributionReportService(session.getMapper(CustomerAttributionMapper.class),session.getMapper(CustomerAttributionQueryMapper.class),new StaffShopScope(mock(StoreShopApi.class)));
        staff(3L,1L);
    }
    @AfterEach void clear(){SecurityContextHolder.clearContext();}

    @Test void invitationIsOpaqueSingleUseAndPermanentBindingIsIdempotent() {
        var invitation=service.issue(null);assertEquals(20,invitation.token().length());
        assertNotEquals(invitation.token(),sql.queryForObject("SELECT token_hash FROM yshop_customer_invitation",String.class));
        member(7L);var view=service.preview(invitation.token());assertEquals("员工3",view.employeeName());
        assertTrue(service.bind(invitation.token()).bound());assertTrue(service.bind(invitation.token()).bound());
        assertEquals(1,sql.queryForObject("SELECT COUNT(*) FROM yshop_customer_attribution",Integer.class));
        member(8L);assertThrows(ServiceException.class,()->service.bind(invitation.token()));
        staff(4L,1L);var other=service.issue(null);member(7L);assertThrows(ServiceException.class,()->service.bind(other.token()));
        assertEquals("员工3",service.mine().employeeName());
    }
    @Test void paidHistoryIncludingDeletedOrRefundedOrdersCannotBeClaimedAsNew() {
        var invite=service.issue(null);order(1,7,1,orderTime,"50",1);sql.update("UPDATE yshop_store_order SET deleted=1,refund_status=2 WHERE id=1");
        member(7L);assertThrows(ServiceException.class,()->service.bind(invite.token()));
        assertEquals(0,sql.queryForObject("SELECT COUNT(*) FROM yshop_customer_attribution",Integer.class));
    }
    @Test void expiredTamperedWrongStaffAndMemberIdentityAreRejected() {
        var invite=service.issue(null);staff(4L,1L);assertThrows(ServiceException.class,()->service.validateIssuedToken(invite.token()));
        assertThrows(ServiceException.class,()->service.bind(invite.token()));
        member(7L);assertThrows(ServiceException.class,()->service.bind("abcdefghijklmnopqrst"));
        sql.update("UPDATE yshop_customer_invitation SET expires_at=?",LocalDateTime.now().minusMinutes(1));
        assertThrows(ServiceException.class,()->service.bind(invite.token()));
    }
    @Test void laterSelfOrderAndOtherServiceEmployeeStillBelongToOriginalEmployee() {
        bindMember(7,3);sql.update("UPDATE yshop_customer_attribution SET business_date=?",today);
        order(1,7,1,orderTime,"80",0);service.captureOrder(1L);service.captureOrder(1L);
        sql.update("UPDATE yshop_store_order SET paid=1,order_state=70,server_id=8 WHERE id=1");
        order(2,7,1,today.plusDays(1).atTime(6,0),"120",0);service.captureOrder(2L);sql.update("UPDATE yshop_store_order SET paid=1,order_state=70,server_id=NULL WHERE id=2");
        staff(3L,1L);var report=reports.report(query(today,today.plusDays(1)));var row=report.employees().get(0);
        assertEquals(3L,row.getEmployeeId());money("200",row.getAmount());assertEquals(1,row.getNewClients());assertEquals(1,row.getConsumingMembers());
        assertEquals(1,row.getRepeatMembers());money("120",row.getRepeatAmount());
        assertEquals(8L,report.lines().get(0).getActualServerId());assertNull(report.lines().get(1).getActualServerId());
    }
    @Test void preBindingOrdersAndUnpaidCancelledRefundedOrdersDoNotBecomePerformance() {
        order(1,7,1,orderTime,"40",0);service.captureOrder(1L);bindMember(7,3);
        for(int i=2;i<=5;i++){order(i,7,1,orderTime,"40",0);service.captureOrder((long)i);}
        sql.update("UPDATE yshop_store_order SET paid=1,order_state=70 WHERE id IN(1,3,4,5)");
        sql.update("UPDATE yshop_store_order SET order_state=80 WHERE id=3");sql.update("UPDATE yshop_store_order SET refund_status=1 WHERE id=4");sql.update("UPDATE yshop_store_order SET deleted=1 WHERE id=5");
        staff(3L,1L);assertTrue(reports.report(query(today,today)).lines().isEmpty());
    }
    @Test void splitInheritsOriginalBusinessDayAndAmountIsNotCountedTwice() {
        bindMember(7,3);sql.update("UPDATE yshop_customer_attribution SET business_date=?",today);
        order(1,7,1,today.plusDays(1).atTime(5,59),"60",0);service.captureOrder(1L);
        order(2,7,1,today.plusDays(1).atTime(6,1),"40",0);service.copyForSplit(1L,2L);
        sql.update("UPDATE yshop_store_order SET paid=1,order_state=70");staff(3L,1L);
        var report=reports.report(query(today,today));money("100",report.employees().get(0).getAmount());
        assertEquals(0,report.employees().get(0).getRepeatMembers());assertEquals(2,report.lines().size());
        assertTrue(reports.report(query(today.plusDays(1),today.plusDays(1))).lines().isEmpty());
    }
    @Test void paymentAfterSixAmDoesNotMoveAnOrderCreatedBeforeBoundary() {
        bindMember(7,3);sql.update("UPDATE yshop_customer_attribution SET business_date=?",today);
        order(1,7,1,today.plusDays(1).atTime(5,59),"60",0);service.captureOrder(1L);sql.update("UPDATE yshop_store_order SET paid=1,order_state=70 WHERE id=1");
        staff(3L,1L);var report=reports.report(query(today,today.plusDays(1)));
        assertFalse(report.lines().get(0).getRepeatPurchase());assertEquals(today,report.lines().get(0).getBusinessDate());
    }
    @Test void crossShopConsumptionKeepsOwnerButReportsStayShopScoped() {
        bindMember(7,3);order(1,7,2,orderTime,"50",0);service.captureOrder(1L);sql.update("UPDATE yshop_store_order SET paid=1,order_state=70");
        staff(3L,1L);assertTrue(reports.report(query(today,today)).lines().isEmpty());
        staff(9L,2L);assertEquals(3L,reports.report(query(today,today)).lines().get(0).getEmployeeId());
        var q=query(today,today);q.setShopId(1L);assertThrows(ServiceException.class,()->reports.report(q));
        assertEquals(1,reports.report(query(today,today)).lines().size());member(7L);assertTrue(service.mine().bound());
    }
    @Test void concurrentDifferentInvitationsCannotOverwriteTheFirstOwner() throws Exception {
        var a=service.issue(null);staff(4L,1L);var b=service.issue(null);
        var gate=new java.util.concurrent.CountDownLatch(1);var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.function.Function<String,java.util.concurrent.Callable<Boolean>> task=token->()->{
            member(7L);
            try{gate.await();service.bind(token);return true;}catch(ServiceException conflict){return false;}
            finally{SecurityContextHolder.clearContext();}
        };
        try{var first=pool.submit(task.apply(a.token()));var second=pool.submit(task.apply(b.token()));gate.countDown();
            assertEquals(1,(first.get(10,java.util.concurrent.TimeUnit.SECONDS)?1:0)+(second.get(10,java.util.concurrent.TimeUnit.SECONDS)?1:0));
            assertEquals(1,sql.queryForObject("SELECT COUNT(*) FROM yshop_customer_attribution",Integer.class));
        }finally{pool.shutdownNow();}
    }
    @Test void invitationUpdateFailureRollsBackNewOwner() {
        var invite=service.issue(null);
        sql.execute("ALTER TABLE yshop_customer_invitation ADD CONSTRAINT deny_usage CHECK(used_by IS NULL)");
        member(7L);assertThrows(RuntimeException.class,()->service.bind(invite.token()));
        assertEquals(0,sql.queryForObject("SELECT COUNT(*) FROM yshop_customer_attribution",Integer.class));
        sql.execute("ALTER TABLE yshop_customer_invitation DROP CONSTRAINT deny_usage");assertTrue(service.bind(invite.token()).bound());
    }
    @Test void missingAmountsRemainUnknownAndRepeatPeopleAreDeduplicated() {
        var first=new AttributionSaleVO();first.setEmployeeId(3L);first.setMemberReference("C1");first.setAmount(new BigDecimal("80"));first.setRepeatPurchase(true);
        var second=new AttributionSaleVO();second.setEmployeeId(3L);second.setMemberReference("C1");second.setRepeatPurchase(true);
        var row=AttributionReportService.summarize(3L,0,List.of(first,second));
        assertNull(row.getAmount());assertNull(row.getRepeatAmount());money("80",row.getKnownAmount());assertEquals(1,row.getRepeatMembers());assertEquals(1,row.getRepeatOrders());
    }
    @Test void zeroPaidOrdersDoNotBlockFirstBindingOrCountAsRepeatConsumption() {
        order(1,7,1,orderTime,"0",1);bindMember(7,3);sql.update("UPDATE yshop_customer_attribution SET business_date=?",today);
        order(2,7,1,today.plusDays(1).atTime(18,0),"0",0);service.captureOrder(2L);sql.update("UPDATE yshop_store_order SET paid=1,order_state=70 WHERE id=2");
        staff(3L,1L);var result=reports.report(query(today,today.plusDays(1)));assertTrue(result.lines().isEmpty());assertEquals(1,result.employees().get(0).getNewClients());assertEquals(0,result.employees().get(0).getRepeatMembers());
    }
    @Test void unknownHistoricalPaymentCannotBeAssumedZeroAndUnknownCurrentDoesNotInflateCounts() {
        var invite=service.issue(null);order(1,7,1,orderTime,"40",1);sql.update("UPDATE yshop_store_order SET payable_amount=NULL,pay_price=NULL WHERE id=1");
        member(7L);assertThrows(ServiceException.class,()->service.bind(invite.token()));
        bindMember(8,3);sql.update("UPDATE yshop_customer_attribution SET business_date=?",today);
        order(2,8,1,today.plusDays(1).atTime(18,0),"40",0);service.captureOrder(2L);sql.update("UPDATE yshop_store_order SET payable_amount=NULL,pay_price=NULL,paid=1,order_state=70 WHERE id=2");
        staff(3L,1L);var row=reports.report(query(today,today.plusDays(1))).employees().get(0);assertEquals(0,row.getRepeatMembers());assertEquals(0,row.getOrderCount());assertEquals(1,row.getUnknownAmountOrders());assertNull(row.getAmount());
    }
    private void bindMember(long member,long employee){staff(employee,1L);var invite=service.issue(null);member(member);service.bind(invite.token());}
    private AttributionQueryVO query(LocalDate from,LocalDate to){var q=new AttributionQueryVO();q.setStartDate(from);q.setEndDate(to);return q;}
    private void order(long id,long member,long shop,LocalDateTime time,String amount,int paid){sql.update("INSERT INTO yshop_store_order(id,order_id,uid,shop_id,server_id,create_time,payable_amount,pay_price,paid) VALUES(?,?,?, ?,8,?,?,?,?)",id,"000123456789012345678901"+id,member,shop,time,amount,amount,paid);}
    private void staff(Long id,Long shop){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(id).setUserType(2).setShopId(shop),"",List.of()));}
    private void member(Long id){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(id).setUserType(1),"",List.of()));}
    private void staff(long id,long shop){staff(Long.valueOf(id),Long.valueOf(shop));}
    private void member(long id){member(Long.valueOf(id));}
    private void money(String n,BigDecimal actual){assertNotNull(actual);assertEquals(0,new BigDecimal(n).compareTo(actual));}
    private void createTable(Class<?> type){var info=TableInfoHelper.getTableInfo(type);var cols=new StringBuilder("id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY");
        for(var f:info.getFieldList()){var t=f.getPropertyType();cols.append(", ").append(f.getColumn()).append(" ").append(t==Long.class?"bigint":t==LocalDateTime.class?"timestamp":t==LocalDate.class?"date":t==Boolean.class||t==Integer.class?"int":t==BigDecimal.class?"decimal(18,4)":"varchar(4096)");if(f.getProperty().equals("deleted"))cols.append(" DEFAULT 0");}
        sql.execute("CREATE TABLE "+info.getTableName()+"("+cols+")");}
}

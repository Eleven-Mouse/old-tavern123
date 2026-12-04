package co.yixiang.yshop.module.order.service.workpayroll;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.PayrollStatementVO.*;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.ProductionReviewController.Correction;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.*;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.DineProductionEventDO;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.ProductionCorrectionDO;
import co.yixiang.yshop.module.order.dal.dataobject.socialreward.SocialRewardSubmissionDO;
import co.yixiang.yshop.module.order.dal.mysql.workpayroll.*;
import co.yixiang.yshop.module.order.dal.mysql.accounting.*;
import co.yixiang.yshop.module.order.dal.mysql.socialreward.SocialRewardSubmissionMapper;
import co.yixiang.yshop.module.order.service.accounting.*;
import co.yixiang.yshop.module.store.api.storeshop.StoreShopApi;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import co.yixiang.yshop.module.system.api.user.dto.AdminUserRespDTO;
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
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PayrollStatementServiceTest {
    private JdbcTemplate sql;
    private PayrollStatementService service;
    private ProductionStatisticsService production;
    private ProductionReviewService review;
    private final LocalDate day=YearMonth.now().minusMonths(1).atDay(10);
    private final String month=YearMonth.from(day).toString();

    @BeforeEach void setup() throws Exception {
        var ds=new JdbcDataSource(); ds.setURL("jdbc:h2:mem:payroll-"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1"); sql=new JdbcTemplate(ds);
        var config=new MybatisConfiguration(); var factory=new MybatisSqlSessionFactoryBean(); factory.setDataSource(ds); factory.setConfiguration(config);
        var sf=factory.getObject();
        for(var type:List.of(WorkPayrollPolicyMapper.class,WorkHourlyRateMapper.class,WorkAttendanceMapper.class,WorkAttendanceAuditMapper.class,
                PayrollStatementMapper.class,PayrollProfileMapper.class,PayrollEntryMapper.class,DineReportingMapper.class,DineProductionEventMapper.class,ProductionCorrectionMapper.class,SocialRewardSubmissionMapper.class)) config.addMapper(type);
        for(var type:List.of(WorkPayrollPolicyDO.class,WorkHourlyRateDO.class,WorkAttendanceDO.class,WorkAttendanceAuditDO.class,
                PayrollStatementDO.class,PayrollProfileDO.class,PayrollEntryDO.class,DineProductionEventDO.class,ProductionCorrectionDO.class,SocialRewardSubmissionDO.class)) createTable(type);
        sql.execute("CREATE TABLE yshop_work_shift(shop_id bigint,employee_id bigint,start_time timestamp,active_slot int,deleted int DEFAULT 0)");
        sql.execute("CREATE TABLE yshop_payroll_reward_source(reward_id bigint PRIMARY KEY,statement_id bigint)");
        sql.execute("CREATE UNIQUE INDEX payroll_revision ON yshop_payroll_statement(shop_id,employee_id,stat_month,revision)");
        sql.execute("CREATE UNIQUE INDEX payroll_request ON yshop_payroll_entry(request_id)");
        sql.execute("CREATE UNIQUE INDEX payroll_reversal ON yshop_payroll_entry(reversed_entry_id)");
        var session=new SqlSessionTemplate(sf); var users=mock(AdminUserApi.class);
        when(users.getUser(anyLong())).thenAnswer(i -> new AdminUserRespDTO().setId(i.getArgument(0)).setNickname("测试员工"));
        when(users.getUserMap(any())).thenReturn(Map.of());
        var scope=new StaffShopScope(mock(StoreShopApi.class));
        var attendance=new WorkAttendanceService(session.getMapper(WorkPayrollPolicyMapper.class),session.getMapper(WorkHourlyRateMapper.class),
                session.getMapper(WorkAttendanceMapper.class),session.getMapper(WorkAttendanceAuditMapper.class),users,scope);
        var target=new PayrollStatementService(session.getMapper(PayrollStatementMapper.class),session.getMapper(PayrollProfileMapper.class),
                session.getMapper(PayrollEntryMapper.class),attendance,session.getMapper(DineReportingMapper.class),scope,users);
        var proxy=new ProxyFactory(target); proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(ds),new AnnotationTransactionAttributeSource())); service=(PayrollStatementService)proxy.getProxy();
        production=new ProductionStatisticsService(session.getMapper(DineReportingMapper.class),scope,users);
        var reviewTarget=new ProductionReviewService(session.getMapper(DineReportingMapper.class),session.getMapper(DineProductionEventMapper.class),
                session.getMapper(ProductionCorrectionMapper.class),mock(co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper.class),
                mock(co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper.class),session.getMapper(PayrollStatementMapper.class),scope,users);
        var reviewProxy=new ProxyFactory(reviewTarget); reviewProxy.setProxyTargetClass(true);
        reviewProxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(ds),new AnnotationTransactionAttributeSource())); review=(ProductionReviewService)reviewProxy.getProxy();
        login(8L,1L);
        sql.update("INSERT INTO yshop_work_payroll_policy(shop_id,effective_from) VALUES(1,?)",day.minusDays(2).atTime(6,0));
        service.addProfile(new Profile(3L,day.minusDays(1),true,true,"主调资格确认"));
        work(3L,5,1); output(3L,60,"杯");
    }
    @AfterEach void clear(){ SecurityContextHolder.clearContext(); }

    @Test void zeroCupsPayHoursAndBonusIsHighestTierWithoutCap() {
        sql.update("DELETE FROM yshop_dine_production_event");
        var row=generate(); money("200",row.getBaseAmount()); money("0",row.getTierAmount());
        sql.update("UPDATE yshop_work_attendance SET hourly_rate=2000"); output(3L,100,"杯");
        row=generate(); money("10000",row.getBaseAmount()); money("300",row.getTierAmount()); money("10300",row.getTotalAmount());
    }

    @Test void unfinishedShiftInSalaryPeriodCannotBeSettledAsZeroHours() {
        sql.update("INSERT INTO yshop_work_shift(shop_id,employee_id,start_time,active_slot) VALUES(1,3,?,1)",day.atTime(18,0));
        assertThrows(ServiceException.class,()->generate());
        sql.update("UPDATE yshop_work_shift SET active_slot=NULL"); assertNotNull(generate());
    }
    @Test void workspaceReadsPaymentAndLatestCheckInBatchWithoutSnapshots() {
        var row=generate(); submit(row);
        var initial=service.workspace(month); assertEquals(1,initial.size()); assertNull(initial.get(0).statement().getSnapshot()); assertFalse(initial.get(0).checked());
        login(3L,1L); service.feedback(row.getId(),new Action(service.detail(row.getId(),true).statement().getVersion(),"本人核对完成"),false);
        assertTrue(service.workspace(month).get(0).checked());
        login(8L,1L); approve(row.getId()); service.pay(row.getId(),new Payment("workspace-payment",new BigDecimal("100"),LocalDate.now(),"银行参考号","已确认支付"));
        money("100",service.workspace(month).get(0).paidAmount());
        login(3L,1L); service.feedback(row.getId(),new Action(service.detail(row.getId(),true).statement().getVersion(),"需再核对"),true);
        assertEquals(1,service.workspace(month).get(0).openIssues()); assertFalse(service.workspace(month).get(0).checked());
        assertTrue(service.workspace(YearMonth.from(day).minusMonths(1).toString()).isEmpty());
        login(8L,2L); assertTrue(service.workspace(month).isEmpty());
    }

    @Test void exportRetainsSavedSnapshotsAndScopesMonthEmployeeAndShop() {
        var row=generate();
        var exported=service.exportStatements(month,3L);
        assertEquals(1,exported.size()); assertEquals(row.getSnapshot(),exported.get(0).getSnapshot());
        assertTrue(service.exportStatements(month,4L).isEmpty());
        assertTrue(service.exportStatements(YearMonth.from(day).minusMonths(1).toString(),null).isEmpty());
        login(8L,2L); assertTrue(service.exportStatements(month,null).isEmpty());
    }
    @Test void productionUsesPerMakerEventsInsteadOfFinalOrderItemOrLegacyPayroll() {
        output(4L,3,"杯");
        var result=production.report(query());
        assertEquals(2,result.rows().size()); assertEquals(60,result.rows().get(0).get("cupCount")); assertEquals(3,result.rows().get(1).get("cupCount"));
        assertTrue(result.rows().stream().noneMatch(r -> r.containsKey("totalAmount") || r.containsKey("hourlyRate")));
    }
    @Test void correctedProductionRequiresRegenerationAndFrozenSalaryUsesDelta() {
        var first=generate(); submit(first); output(3L,1,null);
        var pending=review.list(query(),3L).get(0);
        review.correct(pending.event().getId(),new Correction("correct-output",pending.sourceVersion(),"杯","核对原始订单"));
        assertThrows(ServiceException.class,()->approve(first.getId()));
        var current=service.detail(first.getId(),false).statement();
        service.transition(first.getId(),new Action(current.getVersion(),"来源更新后重算"),"RETURN");
        var corrected=generate(); money("200",corrected.getTierAmount()); submit(corrected); approve(corrected.getId());
        var frozen=service.detail(corrected.getId(),false).statement();
        output(3L,39,null); pending=review.list(query(),3L).stream().filter(r->!r.issues().isEmpty()).findFirst().orElseThrow();
        review.correct(pending.event().getId(),new Correction("correct-later",pending.sourceVersion(),"杯","核对原始订单"));
        money("200",service.detail(frozen.getId(),false).statement().getTierAmount());
        var delta=generate(); money("100",delta.getTierAmount()); money("0",delta.getBaseAmount());
    }
    @Test void profilePreventsWaiterFromReceivingBartenderBonus() {
        service.addProfile(new Profile(4L,day.minusDays(1),true,false,"服务员仅核对已约定工时工资")); work(4L,5,1); output(4L,100,"杯");
        var row=service.generate(new Generate(4L,month)); money("200",row.getBaseAmount()); money("0",row.getTierAmount());
    }
    @Test void pendingAttendanceAndMissingProfileBlockSettlementButMissingUnitDoesNot() {
        sql.update("UPDATE yshop_work_attendance SET status=0"); assertThrows(ServiceException.class,this::generate);
        sql.update("UPDATE yshop_work_attendance SET status=1"); output(3L,1,null);
        assertEquals(61, production.report(query()).rows().get(0).get("cupCount"));
        assertNotNull(generate());
        assertThrows(ServiceException.class,()->service.generate(new Generate(99L,month)));
    }
    @Test void sourceChangesPreventFreezeAndCorrectionBecomesDeltaWithoutChangingFrozenRow() {
        var row=generate(); submit(row); sql.update("UPDATE yshop_work_attendance SET end_time=?,version=1",day.atTime(22,0));
        Long originalId=row.getId(); assertThrows(ServiceException.class,()->approve(originalId));
        var changed=service.detail(row.getId(),false).statement(); service.transition(row.getId(),new Action(changed.getVersion(),"重新核对来源"),"RETURN");
        row=generate(); submit(row); approve(row.getId()); money("360",service.detail(row.getId(),false).statement().getTotalAmount());
        sql.update("UPDATE yshop_work_attendance SET end_time=?,version=2",day.atTime(23,0));
        var delta=generate(); money("40",delta.getBaseAmount()); money("0",delta.getTierAmount());
        money("360",service.detail(row.getId(),false).statement().getTotalAmount()); assertEquals(2,delta.getRevision());
    }
    @Test void rewardsAreClaimedOnceAndLateApprovalIsIncludedEvenFromEarlierBusinessDay() {
        reward(1,day.minusDays(35),1,"20"); reward(2,day,0,"30");
        var row=generate(); money("20",row.getRewardAmount()); submit(row); approve(row.getId());
        assertEquals(1,sql.queryForObject("SELECT COUNT(*) FROM yshop_payroll_reward_source",Integer.class));
        assertThrows(ServiceException.class,this::generate);
        sql.update("UPDATE yshop_social_reward_submission SET status=1 WHERE id=2"); var next=generate(); money("30",next.getRewardAmount()); money("0",next.getBaseAmount());
        submit(next); approve(next.getId()); assertEquals(2,sql.queryForObject("SELECT COUNT(*) FROM yshop_payroll_reward_source",Integer.class));
    }
    @Test void employeeCannotReadOthersOrDraftAndOwnIssueBlocksApprovalUntilResolved() {
        var row=generate(); login(3L,1L); assertThrows(ServiceException.class,()->service.detail(row.getId(),true));
        login(8L,1L); submit(row); assertThrows(ServiceException.class,()->service.detail(row.getId(),true));
        login(3L,1L); var detail=service.detail(row.getId(),true);
        service.feedback(row.getId(),new Action(detail.statement().getVersion(),"工时需要核对"),true);
        assertThrows(ServiceException.class,()->approve(row.getId())); login(8L,1L);
        var issue=service.detail(row.getId(),false).entries().stream().filter(e->"ISSUE".equals(e.getAction())).findFirst().orElseThrow();
        service.resolve(row.getId(),issue.getId(),new Action(service.detail(row.getId(),false).statement().getVersion(),"已核对来源")); approve(row.getId());
        assertEquals("FROZEN",service.detail(row.getId(),false).statement().getStatus());
        login(3L,2L); assertThrows(ServiceException.class,()->service.detail(row.getId(),true));
    }
    @Test void partialPaymentReplayConflictOverpaymentAndReversalAreAuditable() {
        var row=generate(); submit(row); approve(row.getId());
        var req=new Payment("payment-1",new BigDecimal("100"),LocalDate.now(),"银行转账参考号123","实际支付确认");
        service.pay(row.getId(),req); service.pay(row.getId(),req); money("100",service.detail(row.getId(),false).paidAmount());
        assertThrows(ServiceException.class,()->service.pay(row.getId(),new Payment("payment-1",BigDecimal.ONE,LocalDate.now(),"不同凭证","错误重用")));
        assertThrows(ServiceException.class,()->service.pay(row.getId(),new Payment("payment-2",new BigDecimal("301"),LocalDate.now(),"其他凭证","超额")));
        var e=service.detail(row.getId(),false).entries().stream().filter(a->"PAY".equals(a.getAction())).findFirst().orElseThrow();
        var reverse=new Reverse("reverse-1","误登记冲正"); service.reverse(row.getId(),e.getId(),reverse); service.reverse(row.getId(),e.getId(),reverse);
        money("0",service.detail(row.getId(),false).paidAmount()); money("400",service.detail(row.getId(),false).periodOutstanding());
        assertThrows(ServiceException.class,()->service.reverse(row.getId(),e.getId(),new Reverse("reverse-2","不能重复冲正")));
    }
    @Test void concurrentPaymentsCannotExceedOutstanding() throws Exception {
        var row=generate(); submit(row); approve(row.getId()); var gate=new CountDownLatch(1); var pool=Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> job=()->{ login(8L,1L); gate.await(); try { service.pay(row.getId(),new Payment(UUID.randomUUID().toString(),new BigDecimal("300"),LocalDate.now(),"人工凭证","并发登记")); return true; } catch(ServiceException e){ return false; } finally { SecurityContextHolder.clearContext(); } };
            var a=pool.submit(job); var b=pool.submit(job); gate.countDown(); assertEquals(1,(a.get(10,TimeUnit.SECONDS)?1:0)+(b.get(10,TimeUnit.SECONDS)?1:0));
            money("300",service.detail(row.getId(),false).paidAmount());
        } finally { pool.shutdownNow(); }
    }
    @Test void unresolvedPaymentCanBeCheckedAndLateRequestCannotReappearAfterCancellation() {
        var row=generate(); submit(row); approve(row.getId());
        var req=new Payment("lost-request",new BigDecimal("100"),LocalDate.now(),"银行凭证","实际发放");
        assertEquals("CANCEL_PAY",service.resolvePaymentRequest(row.getId(),new Reverse(req.requestId(),"查验并终止未入账请求")));
        assertThrows(ServiceException.class,()->service.pay(row.getId(),req)); money("0",service.detail(row.getId(),false).paidAmount());
        var recorded=new Payment("recorded-request",new BigDecimal("100"),LocalDate.now(),"银行凭证2","实际发放"); service.pay(row.getId(),recorded);
        assertEquals("PAY",service.resolvePaymentRequest(row.getId(),new Reverse(recorded.requestId(),"查验已入账请求"))); money("100",service.detail(row.getId(),false).paidAmount());
    }
    @Test void concurrentFreezesCannotSettleSameLaborOrRewardTwice() throws Exception {
        reward(1,day,1,"20"); var row=generate(); submit(row); int version=service.detail(row.getId(),false).statement().getVersion();
        var gate=new CountDownLatch(1); var pool=Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> job=()->{ login(8L,1L); gate.await(); try { service.transition(row.getId(),new Action(version,"并发审核"),"APPROVE"); return true; } catch(ServiceException e){ return false; } finally { SecurityContextHolder.clearContext(); } };
            var a=pool.submit(job); var b=pool.submit(job); gate.countDown(); assertEquals(1,(a.get(10,TimeUnit.SECONDS)?1:0)+(b.get(10,TimeUnit.SECONDS)?1:0));
            assertEquals(1,sql.queryForObject("SELECT COUNT(*) FROM yshop_payroll_reward_source",Integer.class));
        } finally { pool.shutdownNow(); }
    }
    @Test void migratedSchemaCanBeAppliedTwiceAndRewardClaimRemainsUnique() throws Exception {
        var file=java.nio.file.Path.of("../../sql/20261026-payroll-statements.sql");
        String script=java.nio.file.Files.readString(file);
        // H2不识别MySQL位字面量；仅替换默认值语法，保留列、索引与唯一约束。
        String ddl=script.substring(script.indexOf("-- payroll-statements-schema:start"),script.indexOf("-- payroll-statements-schema:end")).replace("b'0'","0");
        var db=new JdbcDataSource(); db.setURL("jdbc:h2:mem:payroll-ddl-"+UUID.randomUUID()+";MODE=MySQL"); var jdbc=new JdbcTemplate(db);
        try(var connection=db.getConnection()) {
            for(int i=0;i<2;i++) for(String statement:ddl.split(";")) if(!statement.isBlank()) jdbc.execute(statement);
            jdbc.update("INSERT INTO yshop_payroll_reward_source(reward_id,statement_id) VALUES(1,2)");
            assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->jdbc.update("INSERT INTO yshop_payroll_reward_source(reward_id,statement_id) VALUES(1,3)"));
        }
    }
    private PayrollStatementDO generate(){ return service.generate(new Generate(3L,month)); }
    private void submit(PayrollStatementDO row){ service.transition(row.getId(),new Action(row.getVersion(),"提交员工核对"),"SUBMIT"); }
    private void approve(Long id){ login(8L,1L); service.transition(id,new Action(service.detail(id,false).statement().getVersion(),"来源审核通过"),"APPROVE"); }
    private void work(Long employee,int hours,int status){ sql.update("INSERT INTO yshop_work_attendance(shop_id,employee_id,start_time,end_time,hourly_rate,status,version) VALUES(1,?,?,?,?,?,0)",employee,day.atTime(18,0),day.atTime(18,0).plusHours(hours),new BigDecimal("40"),status); }
    private void output(Long employee,int cups,String unit){ sql.update("INSERT INTO yshop_dine_production_event(shop_id,maker_id,quantity,unit_name,completed_time,business_date,day_start) VALUES(1,?,?,?,?,?,'06:00')",employee,cups,unit,day.atTime(20,0),day); }
    private void reward(int id,LocalDate date,int status,String amount){ sql.update("INSERT INTO yshop_social_reward_submission(id,shop_id,employee_id,business_date,status,reward_amount) VALUES(?,1,3,?,?,?)",id,date,status,new BigDecimal(amount)); }
    private co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO query(){ var q=new co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO(); q.setStartDate(day); q.setEndDate(day); return q; }
    private void login(Long id,Long shop){ SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(id).setUserType(2).setShopId(shop),"",List.of())); }
    private void money(String expected,BigDecimal actual){ assertEquals(0,new BigDecimal(expected).compareTo(actual)); }
    private void createTable(Class<?> type){
        var info=TableInfoHelper.getTableInfo(type); var columns=new StringBuilder("id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY");
        for(var f:info.getFieldList()){ var value=f.getPropertyType(); String ddl=value==BigDecimal.class?"decimal(18,4)":value==LocalDateTime.class?"timestamp":value==LocalDate.class?"date":value==Long.class?"bigint":value==Integer.class||value==Boolean.class?"int":"varchar(100000)";
            columns.append(", ").append(f.getColumn()).append(" ").append(ddl); if(f.getProperty().equals("deleted")) columns.append(" DEFAULT 0"); }
        sql.execute("CREATE TABLE "+info.getTableName()+"("+columns+")");
    }
}

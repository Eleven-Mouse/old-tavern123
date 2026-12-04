package co.yixiang.yshop.module.order.service.workpayroll;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.WorkPayrollVO.*;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.*;
import co.yixiang.yshop.module.order.dal.mysql.workpayroll.*;
import co.yixiang.yshop.module.order.service.accounting.StaffShopScope;
import co.yixiang.yshop.module.store.api.storeshop.StoreShopApi;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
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

class WorkAttendanceServiceTest {
    private JdbcTemplate sql;
    private WorkAttendanceService service;
    private WorkPayrollReportService reports;
    private WorkShiftService shifts;
    private WorkShiftService shiftTarget;
    private final LocalDateTime start = LocalDate.now().minusDays(1).atTime(18, 0);

    @BeforeEach void setup() throws Exception {
        var ds = new JdbcDataSource(); ds.setURL("jdbc:h2:mem:work-"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1"); sql = new JdbcTemplate(ds);
        var config = new MybatisConfiguration(); var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(ds); factory.setConfiguration(config);
        var sf = factory.getObject(); for (var type : List.of(WorkShiftMapper.class, WorkPayrollPolicyMapper.class, WorkHourlyRateMapper.class, WorkAttendanceMapper.class, WorkAttendanceAuditMapper.class,
                co.yixiang.yshop.module.order.dal.mysql.accounting.DineReportingMapper.class,
                co.yixiang.yshop.module.order.dal.mysql.accounting.DineProductionEventMapper.class)) config.addMapper(type);
        for (var type : List.of(WorkShiftDO.class, WorkPayrollPolicyDO.class, WorkHourlyRateDO.class, WorkAttendanceDO.class, WorkAttendanceAuditDO.class,
                co.yixiang.yshop.module.order.dal.dataobject.accounting.DineProductionEventDO.class)) createTable(type);
        sql.execute("CREATE UNIQUE INDEX policy_unique ON yshop_work_payroll_policy(shop_id)");
        sql.execute("CREATE UNIQUE INDEX shift_request ON yshop_work_shift(start_request_id)");
        sql.execute("CREATE UNIQUE INDEX shift_active ON yshop_work_shift(employee_id,active_slot)");
        sql.execute("CREATE UNIQUE INDEX shift_attendance ON yshop_work_shift(attendance_id)");
        var session = new SqlSessionTemplate(sf);
        var target = new WorkAttendanceService(session.getMapper(WorkPayrollPolicyMapper.class), session.getMapper(WorkHourlyRateMapper.class), session.getMapper(WorkAttendanceMapper.class), session.getMapper(WorkAttendanceAuditMapper.class), mock(AdminUserApi.class), new StaffShopScope(mock(StoreShopApi.class)));
        var proxy = new ProxyFactory(target); proxy.setProxyTargetClass(true); proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(ds), new AnnotationTransactionAttributeSource()));
        service = (WorkAttendanceService)proxy.getProxy(); login(1L);
        shiftTarget=new WorkShiftService(session.getMapper(WorkShiftMapper.class),session.getMapper(WorkPayrollPolicyMapper.class),
                session.getMapper(WorkHourlyRateMapper.class),service,mock(AdminUserApi.class),new StaffShopScope(mock(StoreShopApi.class)));
        var shiftProxy=new ProxyFactory(shiftTarget); shiftProxy.setProxyTargetClass(true);
        shiftProxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(ds),new AnnotationTransactionAttributeSource()));
        shifts=(WorkShiftService)shiftProxy.getProxy(); shiftTime(start);
        reports = new WorkPayrollReportService(service, session.getMapper(co.yixiang.yshop.module.order.dal.mysql.accounting.DineReportingMapper.class), new StaffShopScope(mock(StoreShopApi.class)));
        sql.update("INSERT INTO yshop_work_payroll_policy(shop_id,effective_from) VALUES(1,?)", start.minusDays(1));
        service.addRate(new RateRequest(1L,3L,new BigDecimal("25"),start.minusHours(1)));
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void realtimeShiftUsesServerTimeAndDoesNotPayUntilFinishedAndConfirmed() {
        var opened=shifts.start(3L,"start-once"); assertEquals(start,opened.getStartTime());
        assertEquals(1,shifts.active().size()); assertTrue(service.list(query()).isEmpty());
        assertTrue(reports.report(query()).daily().isEmpty());
        assertEquals(opened.getId(),shifts.start(3L,"start-once").getId());
        assertThrows(ServiceException.class,()->shifts.start(3L,"start-duplicate"));
        shiftTime(start.plusHours(8)); var closed=shifts.finish(opened.getId(),0);
        assertEquals(start.plusHours(8),closed.getEndTime()); assertTrue(shifts.active().isEmpty());
        var row=service.list(query()).get(0); assertEquals(0,row.getStatus());
        assertNull(reports.report(query()).daily().get(0).getBaseAmount());
        assertEquals(closed.getAttendanceId(),shifts.finish(opened.getId(),0).getAttendanceId());
        assertEquals(opened.getId(),shifts.start(3L,"start-once").getId());
        assertTrue(shifts.active().isEmpty()); assertEquals(1,service.list(query()).size());
        service.confirm(row.getId(),new ConfirmRequest(1L,0));
        assertEquals(0,new BigDecimal("200").compareTo(reports.report(query()).daily().get(0).getBaseAmount()));
    }

    @Test void realtimeSnapshotAndBusinessDayRemainCorrectAcrossSixOClock() {
        shiftTime(start.toLocalDate().plusDays(1).atTime(5,0)); var opened=shifts.start(3L,"cross-six");
        service.addRate(new RateRequest(1L,3L,new BigDecimal("40"),start.toLocalDate().plusDays(1).atTime(5,0)));
        shiftTime(start.toLocalDate().plusDays(1).atTime(7,0)); var closed=shifts.finish(opened.getId(),0);
        var row=service.list(query()).get(0); assertEquals(0,new BigDecimal("25").compareTo(row.getHourlyRate()));
        service.confirm(closed.getAttendanceId(),new ConfirmRequest(1L,0));
        var daily=reports.report(query()).daily(); assertEquals(2,daily.size());
        assertEquals(0,new BigDecimal("25").compareTo(daily.get(0).getBaseAmount()));
        assertEquals(0,new BigDecimal("25").compareTo(daily.get(1).getBaseAmount()));
    }

    @Test void closingShiftRollsBackOnAuditFailureAndPreservesOpenRecord() {
        var row=shifts.start(3L,"audit-failure"); shiftTime(start.plusHours(1));
        sql.execute("ALTER TABLE yshop_work_attendance_audit ADD CONSTRAINT deny_shift CHECK(action<>'SHIFT_COMPLETED')");
        assertThrows(RuntimeException.class,()->shifts.finish(row.getId(),0));
        assertEquals(1,shifts.active().size()); assertTrue(service.list(query()).isEmpty());
    }

    @Test void realtimeScopeMissingRateAndVersionAreEnforced() {
        assertThrows(ServiceException.class,()->shifts.start(99L,"missing-rate"));
        var row=shifts.start(3L,"scope-shift"); shiftTime(start.plusHours(1));
        assertThrows(ServiceException.class,()->shifts.finish(row.getId(),1));
        login(2L); assertTrue(shifts.active().isEmpty());
        assertThrows(ServiceException.class,()->shifts.finish(row.getId(),0));
        SecurityContextHolder.clearContext(); assertThrows(ServiceException.class,()->shifts.active());
    }

    @Test void simultaneousStartsCannotCreateTwoActiveShifts() throws Exception {
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2); var gate=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.Callable<Boolean> startShift=()->{login(1L);try {gate.await();shifts.start(3L,UUID.randomUUID().toString());return true;}catch(ServiceException conflict){return false;}finally{SecurityContextHolder.clearContext();}};
        try {var a=pool.submit(startShift);var b=pool.submit(startShift);gate.countDown();assertEquals(1,(a.get()?1:0)+(b.get()?1:0));assertEquals(1,shifts.active().size());}finally{pool.shutdownNow();}
    }

    private void shiftTime(LocalDateTime now) { shiftTarget.clock=Clock.fixed(now.atZone(ZoneId.systemDefault()).toInstant(),ZoneId.systemDefault()); }

    @Test void saveConfirmReplayCorrectionAndAuditAreTransactional() {
        var row = service.save(request(null, null, start, start.plusHours(4)));
        assertEquals(0, row.getStatus()); service.confirm(row.getId(),new ConfirmRequest(1L,0)); service.confirm(row.getId(),new ConfirmRequest(1L,0));
        assertEquals(2, service.history(row.getId(),1L).size());
        var changed = service.save(request(row.getId(),1,start,start.plusHours(5)));
        assertEquals(0, changed.getStatus()); assertNull(changed.getConfirmedBy());
        assertThrows(ServiceException.class,()->service.confirm(row.getId(),new ConfirmRequest(1L,0)));
        service.confirm(row.getId(),new ConfirmRequest(1L,2)); assertEquals(4,service.history(row.getId(),1L).size());
    }
    @Test void rateSnapshotUsesActualStartAndCannotRetroactivelyRewriteAttendance() {
        var row=service.save(request(null,null,start,start.plusHours(2))); service.confirm(row.getId(),new ConfirmRequest(1L,0));
        service.addRate(new RateRequest(1L,3L,new BigDecimal("40"), start.plusDays(1)));
        assertEquals(0,new BigDecimal("25").compareTo(service.list(query()).get(0).getHourlyRate()));
        assertThrows(ServiceException.class,()->service.addRate(new RateRequest(1L,3L,new BigDecimal("50"),start)));
    }
    @Test void overlapFuturePreActivationAndMissingRateAreRejected() {
        service.save(request(null,null,start,start.plusHours(2)));
        assertThrows(ServiceException.class,()->service.save(request(null,null,start.plusHours(1),start.plusHours(3))));
        assertThrows(ServiceException.class,()->service.save(request(null,null,start.minusDays(2),start.minusDays(2).plusHours(2))));
        assertThrows(ServiceException.class,()->service.save(request(null,null,LocalDateTime.now(),LocalDateTime.now().plusHours(1))));
        var missing = new AttendanceRequest(null,1L,99L,start,start.plusHours(1),null,"实际出勤");
        assertThrows(ServiceException.class,()->service.save(missing));
    }
    @Test void auditWriteFailureRollsBackAttendanceAndVersion() {
        sql.execute("ALTER TABLE yshop_work_attendance_audit ADD CONSTRAINT deny_audit CHECK(action<>'SAVE_DRAFT')");
        assertThrows(RuntimeException.class,()->service.save(request(null,null,start,start.plusHours(2))));
        assertEquals(0,sql.queryForObject("SELECT COUNT(*) FROM yshop_work_attendance",Integer.class));
    }
    @Test void concurrentSameShopRegistrationCannotDoubleCountTheSameHours() throws Exception {
        var gate=new java.util.concurrent.CountDownLatch(1);
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.Callable<Boolean> action=()->{
            login(1L);
            try { gate.await(); service.save(request(null,null,start,start.plusHours(2))); return true; }
            catch (ServiceException conflict) { return false; }
            finally { SecurityContextHolder.clearContext(); }
        };
        try {
            var a=pool.submit(action);var b=pool.submit(action);gate.countDown();
            int successes=(a.get(10,java.util.concurrent.TimeUnit.SECONDS)?1:0)+(b.get(10,java.util.concurrent.TimeUnit.SECONDS)?1:0);
            assertEquals(1,successes);assertEquals(1,service.list(query()).size());
        } finally { pool.shutdownNow(); }
    }
    @Test void shopAndAnonymousIsolation() {
        var row=service.save(request(null,null,start,start.plusHours(2)));
        login(2L); assertThrows(ServiceException.class,()->service.confirm(row.getId(),new ConfirmRequest(1L,0)));
        login(1L); assertNotNull(service.policy(1L)); assertEquals(1, service.list(query()).size());
        SecurityContextHolder.clearContext(); assertThrows(ServiceException.class,()->service.list(query()));
    }
    @Test void activationIsExplicitAndPreservesExistingEffectiveTime() {
        var original=service.policy(1L).getEffectiveFrom(); assertEquals(original,service.activate(1L).getEffectiveFrom());
        login(2L); assertNull(service.policy(2L)); var policy=service.activate(2L); assertTrue(policy.getEffectiveFrom().isAfter(LocalDateTime.now().minusMinutes(1)));
        assertEquals(policy.getEffectiveFrom(),service.activate(2L).getEffectiveFrom());
    }
    @Test void actualReportJoinsConfirmedHoursWithOutputAndDisabledShopsStayEmpty() {
        var row=service.save(request(null,null,start,start.plusHours(4))); service.confirm(row.getId(),new ConfirmRequest(1L,0));
        var zero=reports.report(query()); assertTrue(zero.enabled()); assertEquals(1,zero.daily().size());
        assertEquals(0,new BigDecimal("100").compareTo(zero.daily().get(0).getTotalAmount()));
        sql.update("INSERT INTO yshop_dine_production_event(shop_id,maker_id,quantity,unit_name,completed_time,business_date,day_start) VALUES(1,3,30,'杯',?,?,'06:00')",start.plusHours(1),start.toLocalDate());
        var result=reports.report(query()); assertEquals(30,result.daily().get(0).getCupCount());
        assertEquals(0,new BigDecimal("200").compareTo(result.daily().get(0).getTotalAmount()));
        login(2L); assertFalse(reports.report(query()).enabled()); assertTrue(reports.report(query()).daily().isEmpty());
    }
    private AttendanceRequest request(Long id,Integer version,LocalDateTime from,LocalDateTime to) { return new AttendanceRequest(id,1L,3L,from,to,version,"实际出勤核对"); }
    private ReportQueryVO query() { var q=new ReportQueryVO(); q.setStartDate(start.toLocalDate()); q.setEndDate(start.toLocalDate().plusDays(2)); return q; }
    private void login(Long shop) { SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(8L).setUserType(2).setShopId(shop),"",List.of())); }
    private void createTable(Class<?> type) {
        var info=TableInfoHelper.getTableInfo(type); var columns=new StringBuilder("id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY");
        for(var field:info.getFieldList()) { var value=field.getPropertyType(); String ddl=value==BigDecimal.class?"decimal(18,4)":value==LocalDateTime.class?"timestamp":value==Long.class?"bigint":value==Integer.class||value==Boolean.class?"int":"varchar(16000)"; columns.append(", ").append(field.getColumn()).append(" ").append(ddl); if(field.getProperty().equals("deleted"))columns.append(" DEFAULT 0"); }
         sql.execute("CREATE TABLE "+info.getTableName()+"("+columns+")");
    }
}

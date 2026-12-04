package co.yixiang.yshop.module.order.service.accounting;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.order.controller.admin.reporting.ReportQueryVO;
import co.yixiang.yshop.module.order.controller.admin.workpayroll.ProductionReviewController.Correction;
import co.yixiang.yshop.module.order.dal.dataobject.accounting.*;
import co.yixiang.yshop.module.order.dal.dataobject.workpayroll.WorkPayrollPolicyDO;
import co.yixiang.yshop.module.order.dal.mysql.accounting.*;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.dal.mysql.storeordercartinfo.StoreOrderCartInfoMapper;
import co.yixiang.yshop.module.order.dal.mysql.workpayroll.PayrollStatementMapper;
import co.yixiang.yshop.module.order.dal.mysql.workpayroll.WorkPayrollPolicyMapper;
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
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProductionReviewServiceTest {
    private JdbcTemplate sql;
    private ProductionReviewService service;
    private final LocalDate day = LocalDate.now().minusDays(2);

    @BeforeEach void setup() throws Exception {
        var ds = new JdbcDataSource(); ds.setURL("jdbc:h2:mem:production-review-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        sql = new JdbcTemplate(ds);
        var config = new MybatisConfiguration(); var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(ds); factory.setConfiguration(config);
        var sf = factory.getObject();
        for (var mapper : List.of(DineReportingMapper.class, DineProductionEventMapper.class, ProductionCorrectionMapper.class,
                PayrollStatementMapper.class, WorkPayrollPolicyMapper.class)) config.addMapper(mapper);
        for (var type : List.of(DineProductionEventDO.class, ProductionCorrectionDO.class, WorkPayrollPolicyDO.class)) createTable(type);
        sql.execute("CREATE UNIQUE INDEX correction_event ON yshop_dine_production_correction(event_id)");
        sql.execute("CREATE UNIQUE INDEX correction_request ON yshop_dine_production_correction(request_id)");
        var session = new SqlSessionTemplate(sf); var users = mock(AdminUserApi.class);
        when(users.getUser(anyLong())).thenAnswer(i -> new AdminUserRespDTO().setId(i.getArgument(0)).setNickname("员工甲"));
        var orders = mock(StoreOrderMapper.class); var items = mock(StoreOrderCartInfoMapper.class);
        when(orders.selectBatchIds(anyCollection())).thenReturn(List.of()); when(items.selectBatchIds(anyCollection())).thenReturn(List.of());
        var target = new ProductionReviewService(session.getMapper(DineReportingMapper.class), session.getMapper(DineProductionEventMapper.class),
                session.getMapper(ProductionCorrectionMapper.class), orders, items, session.getMapper(PayrollStatementMapper.class),
                new StaffShopScope(mock(StoreShopApi.class)), users);
        var proxy = new ProxyFactory(target); proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(ds), new AnnotationTransactionAttributeSource()));
        service = (ProductionReviewService) proxy.getProxy();
        login(8L, 1L);
        sql.update("INSERT INTO yshop_work_payroll_policy(shop_id,effective_from) VALUES(1,?)", day.minusDays(2).atStartOfDay());
        sql.update("INSERT INTO yshop_dine_production_event(id,shop_id,order_id,item_id,product_id,maker_id,quantity,unit_name,completed_time,business_date,day_start,request_key) VALUES(1,1,11,12,13,3,2,NULL,?,?,'06:00','ready')", day.atTime(20, 0), day);
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void detailsIncludeNormalRecordsAsWellAsExceptions() {
        sql.update("UPDATE yshop_dine_production_event SET unit_name='杯' WHERE id=1");
        assertTrue(service.list(query(), 3L).isEmpty());
        assertEquals(1, service.details(query(), 3L).size());
    }

    @Test void missingUnitRequiresEvidenceAndKeepsOriginalAuditOnIdempotentRetry() {
        var row = service.list(query(), 3L).get(0);
        assertEquals(List.of("出品单位缺失"), row.issues());
        var req = new Correction("request-1", row.sourceVersion(), "杯", "已核对原始订单");
        service.correct(1L, req); service.correct(1L, req);
        assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_production_correction", Integer.class));
        assertEquals("杯", sql.queryForObject("SELECT unit_name FROM yshop_dine_production_event WHERE id=1", String.class));
        var changed = service.list(query(), 3L).get(0);
        assertTrue(changed.issues().isEmpty()); assertEquals(8L, changed.correction().getOperatorId());
        assertTrue(changed.correction().getBeforeData().contains("\"dayStart\":\"06:00\""));
        assertTrue(changed.correction().getAfterData().contains("\"unitName\":\"杯\""));
        assertThrows(ServiceException.class, () -> service.correct(1L, new Correction("request-2", row.sourceVersion(), "杯", "重复处理")));
        assertThrows(ServiceException.class, () -> service.correct(1L, new Correction("request-1", row.sourceVersion(), "瓶", "已核对原始订单")));
    }

    @Test void crossShopAndStaleRequestsAreRejected() {
        var row = service.list(query(), 3L).get(0); var req = new Correction("request-1", row.sourceVersion(), "杯", "核对原单");
        login(8L, 2L); assertThrows(ServiceException.class, () -> service.correct(1L, req));
        login(8L, 1L); sql.update("UPDATE yshop_dine_production_event SET quantity=3 WHERE id=1");
        assertThrows(ServiceException.class, () -> service.correct(1L, req));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_production_correction", Integer.class));
    }

    @Test void authorizedOperatorCanCorrectOwnRecord() {
        var row = service.list(query(), 3L).get(0);
        login(3L, 1L);
        service.correct(1L, new Correction("own", row.sourceVersion(), "杯", "核对原单"));
        assertEquals(3L, service.list(query(), 3L).get(0).correction().getOperatorId());
    }

    @Test void oldBoundaryUsesActualCompletedTimeAndCannotAlterKnownUnit() {
        sql.update("UPDATE yshop_dine_production_event SET unit_name='瓶',day_start='00:00',completed_time=?,business_date=? WHERE id=1", day.atTime(5, 0), day);
        var row = service.list(query(), 3L).get(0);
        assertEquals(day.minusDays(1).toString(), row.correctedBusinessDate());
        assertThrows(ServiceException.class, () -> service.correct(1L, new Correction("one", row.sourceVersion(), "杯", "核对时间")));
        service.correct(1L, new Correction("two", row.sourceVersion(), "瓶", "核对时间"));
        assertEquals(day.minusDays(1), sql.queryForObject("SELECT business_date FROM yshop_dine_production_event WHERE id=1", LocalDate.class));
        assertEquals("06:00", sql.queryForObject("SELECT day_start FROM yshop_dine_production_event WHERE id=1", String.class));
    }

    @Test void simultaneousCorrectionsCannotDoubleCountOrOverwriteAudit() throws Exception {
        String version = service.list(query(), 3L).get(0).sourceVersion();
        var gate = new CountDownLatch(1); var pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> task = () -> { login(8L, 1L); gate.await();
                try { service.correct(1L, new Correction(UUID.randomUUID().toString(), version, "杯", "核对原单")); return true; }
                catch (ServiceException e) { return false; } finally { SecurityContextHolder.clearContext(); } };
            var a = pool.submit(task); var b = pool.submit(task); gate.countDown();
            assertEquals(1, (a.get(10, TimeUnit.SECONDS) ? 1 : 0) + (b.get(10, TimeUnit.SECONDS) ? 1 : 0));
            assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_production_correction", Integer.class));
            assertEquals(2, sql.queryForObject("SELECT quantity FROM yshop_dine_production_event WHERE id=1", Integer.class));
        } finally { pool.shutdownNow(); }
    }
    @Test void auditInsertFailureRollsBackEventChange() {
        String version = service.list(query(), 3L).get(0).sourceVersion();
        sql.execute("ALTER TABLE yshop_dine_production_correction ADD CONSTRAINT reject_failure CHECK (reason <> 'fail')");
        assertThrows(Exception.class, () -> service.correct(1L, new Correction("rollback", version, "杯", "fail")));
        assertNull(sql.queryForObject("SELECT unit_name FROM yshop_dine_production_event WHERE id=1", String.class));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_dine_production_correction", Integer.class));
    }
    @Test void migrationAndFullSchemaMatchAndUniqueKeysSurviveRepeatedCreation() throws Exception {
        var migration = java.nio.file.Files.readString(java.nio.file.Path.of("../../sql/20261027-production-review.sql"));
        var full = java.nio.file.Files.readString(java.nio.file.Path.of("../../sql/yixiang-drink-open-full.sql"));
        String marker = "CREATE TABLE IF NOT EXISTS `yshop_dine_production_correction`";
        String migrationTable = migration.substring(migration.indexOf(marker), migration.indexOf(';', migration.indexOf(marker)) + 1);
        String fullTable = full.substring(full.indexOf(marker), full.indexOf(';', full.indexOf(marker)) + 1);
        assertEquals(migrationTable.replace("\r\n", "\n"), fullTable.replace("\r\n", "\n"));
        var db = new JdbcDataSource(); db.setURL("jdbc:h2:mem:production-review-ddl-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var ddl = new JdbcTemplate(db); String h2Table = migrationTable.replace("b'0'", "0");
        ddl.execute(h2Table); ddl.execute(h2Table);
        String insert = "INSERT INTO yshop_dine_production_correction(event_id,shop_id,operator_id,request_id,source_version,reason,before_data,after_data) VALUES(?,1,8,?,'v','理由','{}','{}')";
        ddl.update(insert, 1L, "one");
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> ddl.update(insert, 1L, "two"));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> ddl.update(insert, 2L, "one"));
    }
    private ReportQueryVO query() { var query = new ReportQueryVO(); query.setStartDate(day); query.setEndDate(day); return query; }
    private void login(Long id, Long shop) { SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(id).setUserType(2).setShopId(shop), "", List.of())); }
    private void createTable(Class<?> type) {
        var info = TableInfoHelper.getTableInfo(type); var columns = new StringBuilder("id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY");
        for (var field : info.getFieldList()) {
            var value = field.getPropertyType(); String ddl = value == LocalDateTime.class ? "timestamp" : value == LocalDate.class ? "date" : value == Long.class ? "bigint" : value == Integer.class || value == Boolean.class ? "int" : "varchar(100000)";
            columns.append(", ").append(field.getColumn()).append(" ").append(ddl); if (field.getProperty().equals("deleted")) columns.append(" DEFAULT 0");
        }
        sql.execute("CREATE TABLE " + info.getTableName() + "(" + columns + ")");
    }
}

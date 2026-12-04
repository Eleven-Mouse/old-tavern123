package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.module.order.api.table.TableOrderStateApiImpl;
import co.yixiang.yshop.module.store.controller.admin.table.vo.TableOperateReqVO;
import co.yixiang.yshop.module.store.dal.dataobject.table.*;
import co.yixiang.yshop.module.store.dal.mysql.table.*;
import co.yixiang.yshop.module.store.dal.redis.table.TableStatusRedisDAO;
import co.yixiang.yshop.module.store.service.table.*;
import co.yixiang.yshop.module.infra.api.websocket.WebSocketSenderApi;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.List;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TableOrderMysqlConcurrencyTest {
    DineBatchServiceTest fixture;
    TableServiceImpl tables;
    TransactionTemplate transaction;

    @BeforeEach void setup() throws Exception {
        Assumptions.assumeTrue(Boolean.getBoolean("codex.batch.mysql"));
        fixture = new DineBatchServiceTest();
        fixture.setup();
        var sql = fixture.sql;
        for (String name : List.of("yshop_table_business_session", "yshop_table_session", "yshop_table"))
            sql.execute("DROP TABLE IF EXISTS " + name);
        var config = new MybatisConfiguration();
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(sql.getDataSource()); factory.setConfiguration(config);
        var session = new SqlSessionTemplate(factory.getObject());
        for (var type : List.of(TableMapper.class, TableSessionMapper.class, TableBusinessSessionMapper.class)) config.addMapper(type);
        for (var type : List.of(TableDO.class, TableSessionDO.class, TableBusinessSessionDO.class)) fixture.createTable(type);
        sql.update("INSERT INTO yshop_table(id,shop_id,table_code,qr_token,status,deleted) VALUES(5,1,'A05','qr',1,0)");
        sql.update("INSERT INTO yshop_table_session(id,table_id,session_token,expire_time,deleted) VALUES(1,5,'valid',DATE_ADD(NOW(), INTERVAL 1 HOUR),0)");
        var mapper = session.getMapper(TableMapper.class);
        var access = session.getMapper(TableSessionMapper.class);
        var orderState = new TableOrderStateApiImpl(fixture.orders);
        var cache = mock(TableStatusRedisDAO.class);
        var runtime = new TableRuntimeService(mapper, session.getMapper(TableBusinessSessionMapper.class), access,
                orderState, cache, mock(WebSocketSenderApi.class));
        tables = new TableServiceImpl();
        fixture.set(tables, "tableMapper", mapper); fixture.set(tables, "tableSessionMapper", access);
        fixture.set(tables, "tableLogMapper", mock(TableLogMapper.class));
        fixture.set(tables, "tableStatusRedisDAO", cache); fixture.set(tables, "tableRuntimeApi", runtime);
        fixture.set(tables, "tableOrderStateApi", orderState);
        DineBatchService target = AopTestUtils.getTargetObject(fixture.service);
        fixture.set(target, "tables", runtime); fixture.set(target, "tableService", tables);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(sql.getDataSource()));
    }

    @Test void orderFirstBlocksClear() throws Exception { verifyRace(false, true); }
    @Test void orderFirstBlocksDelete() throws Exception { verifyRace(true, true); }
    @Test void clearFirstInvalidatesOrderAccess() throws Exception { verifyRace(false, false); }
    @Test void deleteFirstPreventsOrder() throws Exception { verifyRace(true, false); }

    void verifyRace(boolean delete, boolean orderFirst) throws Exception {
        var held = new CountDownLatch(1); var release = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = pool.submit(() -> transaction.executeWithoutResult(status -> {
                if (orderFirst) fixture.send("race-order"); else manage(delete);
                held.countDown();
                try { if (!release.await(15, TimeUnit.SECONDS)) throw new IllegalStateException("等待超时"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            }));
            assertTrue(held.await(15, TimeUnit.SECONDS));
            var started = new CountDownLatch(1);
            Future<?> second = pool.submit(() -> transaction.executeWithoutResult(status -> {
                started.countDown();
                if (orderFirst) manage(delete); else fixture.send("race-order");
            }));
            assertTrue(started.await(5, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> second.get(300, TimeUnit.MILLISECONDS));
            release.countDown(); first.get(15, TimeUnit.SECONDS);
            var failure = assertThrows(ExecutionException.class, () -> second.get(15, TimeUnit.SECONDS));
            assertInstanceOf(co.yixiang.yshop.framework.common.exception.ServiceException.class, failure.getCause());
            String expected = orderFirst ? (delete ? "桌台存在未结账订单，无法删除" : "桌台存在未结束订单，无法清台")
                    : (delete ? "桌台不存在" : "桌台会话已失效，请重新扫码");
            assertEquals(expected, failure.getCause().getMessage());
            assertEquals(orderFirst ? 1 : 0, fixture.sql.queryForObject("SELECT COUNT(*) FROM yshop_store_order WHERE deleted=0", Integer.class));
            assertEquals(delete && !orderFirst ? 0 : 1, fixture.sql.queryForObject("SELECT COUNT(*) FROM yshop_table WHERE id=5 AND deleted=0", Integer.class));
            if (!orderFirst && !delete)
                assertEquals(0, fixture.sql.queryForObject("SELECT COUNT(*) FROM yshop_table_session WHERE table_id=5 AND closed_time IS NULL AND deleted=0", Integer.class));
        } finally { release.countDown(); pool.shutdownNow(); }
    }

    void manage(boolean delete) {
        if (delete) tables.deleteTable(5L);
        else { var request = new TableOperateReqVO(); request.setTableId(5L); request.setAction(5); tables.operate(request); }
    }
}

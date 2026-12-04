package co.yixiang.yshop.module.store.service.tablet;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.store.dal.mysql.tablet.TabletDeviceMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TabletDeviceListTest {
    @Test void revokedDevicesDisappearButPendingPairingRemains() throws Exception {
        var ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:tablet-list-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var sql = new JdbcTemplate(ds);
        sql.execute("CREATE TABLE yshop_tablet_device(id bigint primary key, device_code varchar(64), name varchar(50), shop_id bigint, owner_id bigint, pairing_hash varchar(64), pairing_expires timestamp, token_hash varchar(64), token_expires timestamp, revoked boolean, creator varchar(64), create_time timestamp, updater varchar(64), update_time timestamp, deleted int default 0)");
        sql.update("INSERT INTO yshop_tablet_device(id, device_code, name, shop_id, pairing_hash, token_hash, revoked) VALUES (1, 'paired', '平板', 1, null, 'token', false), (2, 'pending', '平板', 1, 'pairing', null, true), (3, 'revoked', '平板', 1, null, null, true), (4, 'other', '平板', 2, null, 'token', false)");
        var config = new MybatisConfiguration();
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(ds); factory.setConfiguration(config);
        var sessionFactory = factory.getObject();
        config.addMapper(TabletDeviceMapper.class);
        var service = new TabletDeviceService(new SqlSessionTemplate(sessionFactory).getMapper(TabletDeviceMapper.class), null, null, null);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(3L).setUserType(2).setShopId(1L), "", List.of()));
        try {
            assertEquals(List.of(2L, 1L), service.activeList().stream().map(TabletDeviceService.Device::id).toList());
            service.revoke(2L);
            assertEquals(List.of(1L), service.activeList().stream().map(TabletDeviceService.Device::id).toList());
            assertEquals(3, service.list().size());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}

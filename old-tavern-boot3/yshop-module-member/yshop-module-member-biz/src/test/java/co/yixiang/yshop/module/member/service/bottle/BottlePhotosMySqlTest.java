package co.yixiang.yshop.module.member.service.bottle;

import co.yixiang.yshop.module.infra.api.file.BottlePhotoApi;
import co.yixiang.yshop.module.member.dal.mysql.bottle.*;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="BOTTLE_MYSQL_URL", matches="jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/bottle_lab.*")
class BottlePhotosMySqlTest {
    private JdbcTemplate sql; private BottlePhotosService service; private TransactionTemplate transaction;
    @BeforeEach void setup() throws Exception {
        var ds = new DriverManagerDataSource(System.getenv("BOTTLE_MYSQL_URL"), "root", ""); sql = new JdbcTemplate(ds);
        String dir = sql.queryForObject("SELECT @@datadir", String.class);
        assertTrue(dir != null && dir.replace('\\','/').contains("/bottle-mysql/data/"));
        assertEquals("bottle_lab", sql.queryForObject("SELECT DATABASE()", String.class));
        var config = new MybatisConfiguration(); var factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(ds); factory.setConfiguration(config);
        var sf = factory.getObject(); config.addMapper(BottleStorageMapper.class); config.addMapper(BottlePhotoMapper.class); config.addMapper(MemberUserMapper.class);
        var session = new SqlSessionTemplate(sf); var target = new BottlePhotosService();
        ReflectionTestUtils.setField(target, "storage", session.getMapper(BottleStorageMapper.class));
        ReflectionTestUtils.setField(target, "photos", session.getMapper(BottlePhotoMapper.class));
        ReflectionTestUtils.setField(target, "members", session.getMapper(MemberUserMapper.class));
        var files = mock(BottlePhotoApi.class); when(files.thumbnail(anyString())).thenReturn(new byte[]{1}); ReflectionTestUtils.setField(target, "files", files);
        var manager = new DataSourceTransactionManager(ds); transaction = new TransactionTemplate(manager);
        var proxy = new ProxyFactory(target); proxy.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource())); service = (BottlePhotosService) proxy.getProxy();
    }
    private BottlePhotosService.Create request(String key) {
        String expiry = LocalDateTime.now().plusDays(1).withMinute(0).format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm"));
        return new BottlePhotosService.Create(14L,"wine","700ml",List.of("one.JPG","two.png","three"),2,expiry,"remark",key);
    }
    @Test void savesAllImagesAndRetryDoesNotDuplicate() {
        var req = request("multi_" + UUID.randomUUID().toString().replace("-", ""));
        Long id = service.create(req,9L); assertEquals(id, service.create(req,9L));
        assertEquals(3, sql.queryForObject("SELECT COUNT(*) FROM yshop_bottle_storage_photo WHERE storage_id=?", Integer.class,id));
        assertEquals(List.of("one.JPG","two.png","three"), service.adminPhotos(14L,id).stream().map(BottlePhotosService.Photo::url).toList());
        var ids = service.customerPhotoIds(14L,id); assertEquals(3, ids.size());
        assertThrows(RuntimeException.class, () -> service.customerPhotoIds(25L,id));
        assertArrayEquals(new byte[]{1}, service.customerPhoto(14L,id,ids.get(0)));
    }
    @Test void rollsBackMainRecordAndAllImagesTogether() {
        var req = request("multi_rollback_" + UUID.randomUUID().toString().replace("-", ""));
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> { service.create(req,9L); throw new IllegalStateException("rollback"); }));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM yshop_bottle_storage WHERE request_id=?", Integer.class,req.requestId()));
    }
}

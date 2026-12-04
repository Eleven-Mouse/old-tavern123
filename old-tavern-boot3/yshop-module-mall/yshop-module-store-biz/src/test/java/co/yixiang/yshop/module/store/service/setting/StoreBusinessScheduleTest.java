package co.yixiang.yshop.module.store.service.setting;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import co.yixiang.yshop.module.store.controller.admin.setting.StoreBusinessScheduleVO;
import co.yixiang.yshop.module.store.dal.mysql.setting.StoreOperationSettingMapper;
import co.yixiang.yshop.module.store.dal.mysql.setting.StoreBusinessDaySettingMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import jakarta.validation.Validation;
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
import static org.junit.jupiter.api.Assertions.*;

class StoreBusinessScheduleTest {
    private JdbcTemplate sql;
    private StoreBusinessScheduleService service;
    private StoreOperationSettingService legacy;

    @BeforeEach void setup() throws Exception {
        var ds=new JdbcDataSource();ds.setURL("jdbc:h2:mem:business-day-"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1");
        sql=new JdbcTemplate(ds);
        String audit=",creator varchar(64),create_time timestamp,updater varchar(64),update_time timestamp,deleted int DEFAULT 0";
        sql.execute("CREATE TABLE yshop_store_operation_setting(id bigint AUTO_INCREMENT PRIMARY KEY,shop_id bigint UNIQUE,opening_time varchar(5),closing_time varchar(5),order_reminder_enabled boolean,backup_reminder_enabled boolean,currency_unit varchar(5),popup_notification_enabled boolean,sms_notification_enabled boolean,wechat_notification_enabled boolean"+audit+")");
        sql.execute("CREATE TABLE yshop_store_business_day_setting(id bigint AUTO_INCREMENT PRIMARY KEY,shop_id bigint UNIQUE,business_day_start varchar(5)"+audit+")");
        var config=new MybatisConfiguration();var factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(config);
        var sf=factory.getObject();config.addMapper(StoreOperationSettingMapper.class);config.addMapper(StoreBusinessDaySettingMapper.class);
        var session=new SqlSessionTemplate(sf);legacy=new StoreOperationSettingService(session.getMapper(StoreOperationSettingMapper.class));
        var target=new StoreBusinessScheduleService(legacy,session.getMapper(StoreBusinessDaySettingMapper.class));
        var proxy=new ProxyFactory(target);proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(ds),new AnnotationTransactionAttributeSource()));
        service=(StoreBusinessScheduleService)proxy.getProxy();login(1L,2);
    }
    @AfterEach void clear(){SecurityContextHolder.clearContext();}

    @Test void defaultsAreSixAmWithoutWritingRows(){
        var setting=service.get(1L);assertEquals("06:00",setting.getBusinessDayStart());assertEquals("10:00",setting.getOpeningTime());
        assertEquals(0,sql.queryForObject("SELECT COUNT(*) FROM yshop_store_business_day_setting",Integer.class));
    }
    @Test void overnightHoursAndFixedBoundaryPersistTogether(){
        var req=request(1L,"06:00");service.save(req);var saved=service.get(1L);
        assertEquals("18:00",saved.getOpeningTime());assertEquals("02:00",saved.getClosingTime());assertEquals("06:00",saved.getBusinessDayStart());
        assertEquals(LocalDate.of(2026,10,20),service.getRule(1L).dateOf(LocalDateTime.parse("2026-10-21T05:59:59")));
        assertEquals(LocalDate.of(2026,10,21),service.getRule(1L).dateOf(LocalDateTime.parse("2026-10-21T06:00:00")));
    }
    @Test void updatingRuleKeepsOneRowAndOtherShopDefault(){
        service.save(request(1L,"06:00"));assertThrows(ServiceException.class,()->service.save(request(1L,"07:15")));assertEquals("06:00",service.getRule(1L).startTime());
        assertEquals(1,sql.queryForObject("SELECT COUNT(*) FROM yshop_store_business_day_setting",Integer.class));assertEquals("06:00",service.getRule(2L).startTime());
    }
    @Test void legacyNotificationSaveDoesNotResetBoundary(){
        service.save(request(1L,"06:00"));var old=service.get(1L);old.setOrderReminderEnabled(false);legacy.save(old);
        assertEquals("06:00",service.getRule(1L).startTime());assertFalse(service.get(1L).getOrderReminderEnabled());
    }
    @Test void rejectingNonSixBoundaryDoesNotChangeOpeningHours(){
        service.save(request(1L,"06:00"));sql.execute("ALTER TABLE yshop_store_business_day_setting ADD CONSTRAINT reject_four CHECK(business_day_start<>'04:00')");
        var req=request(1L,"04:00");req.setOpeningTime("19:00");assertThrows(RuntimeException.class,()->service.save(req));
        assertEquals("18:00",service.get(1L).getOpeningTime());assertEquals("06:00",service.getRule(1L).startTime());
    }
    @Test void shopScopeAndStaffIdentityAreRequired(){
        assertThrows(ServiceException.class,()->service.get(2L));assertThrows(ServiceException.class,()->service.save(request(2L,"06:00")));
        login(1L,1);assertThrows(ServiceException.class,()->service.get(1L));SecurityContextHolder.clearContext();assertThrows(ServiceException.class,()->service.save(request(1L,"06:00")));
        login(null,2);service.save(request(2L,"06:00"));assertEquals("06:00",service.get(2L).getBusinessDayStart());
    }
    @Test void timeFormatPositiveShopAndNonZeroRangeAreValidated(){
        try(var factory=Validation.buildDefaultValidatorFactory()){
            var validator=factory.getValidator();assertTrue(validator.validate(request(1L,"06:00")).isEmpty());
            for(String value:List.of("24:00","6:00","06:60",""))assertFalse(validator.validate(request(1L,value)).isEmpty());
            var req=request(0L,"06:00");assertFalse(validator.validate(req).isEmpty());req=request(1L,"06:00");req.setClosingTime(req.getOpeningTime());assertFalse(validator.validate(req).isEmpty());
        }
    }
    @Test void defaultBoundaryHandlesExactTimeAndYearChange(){
        var rule=new BusinessDayRule(BusinessDayRule.DEFAULT_START_TIME);
        assertEquals(LocalDate.of(2025,12,31),rule.dateOf(LocalDateTime.parse("2026-01-01T05:59:59.999999999")));
        assertEquals(LocalDate.of(2026,1,1),rule.dateOf(LocalDateTime.parse("2026-01-01T06:00:00")));
        assertEquals(LocalDateTime.parse("2026-01-01T06:00:00"),rule.startsAt(LocalDate.of(2026,1,1)));
    }
    @Test void midnightBoundaryMeansCalendarDay(){
        var rule=new BusinessDayRule("00:00");assertEquals(LocalDate.of(2026,1,1),rule.dateOf(LocalDateTime.parse("2026-01-01T00:00:00")));
        assertThrows(IllegalArgumentException.class,()->new BusinessDayRule("24:00"));
    }
    private StoreBusinessScheduleVO request(Long shop,String boundary){
        var req=new StoreBusinessScheduleVO();req.setShopId(shop);req.setOpeningTime("18:00");req.setClosingTime("02:00");req.setBusinessDayStart(boundary);
        req.setOrderReminderEnabled(true);req.setBackupReminderEnabled(true);req.setCurrencyUnit("CNY");req.setPopupNotificationEnabled(true);req.setSmsNotificationEnabled(false);req.setWechatNotificationEnabled(false);return req;
    }
    private void login(Long shop,int type){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(3L).setShopId(shop).setUserType(type),"",List.of()));}
}

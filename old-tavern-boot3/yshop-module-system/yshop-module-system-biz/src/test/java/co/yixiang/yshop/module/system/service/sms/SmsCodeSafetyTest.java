package co.yixiang.yshop.module.system.service.sms;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.mybatis.core.enums.SqlConstants;
import co.yixiang.yshop.framework.test.core.ut.BaseDbUnitTest;
import co.yixiang.yshop.module.system.api.sms.dto.code.SmsCodeUseReqDTO;
import co.yixiang.yshop.module.system.api.sms.dto.code.SmsCodeValidateReqDTO;
import co.yixiang.yshop.module.system.dal.dataobject.sms.SmsCodeDO;
import co.yixiang.yshop.module.system.dal.mysql.sms.SmsCodeMapper;
import co.yixiang.yshop.module.system.framework.sms.config.SmsCodeProperties;
import com.baomidou.mybatisplus.annotation.DbType;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.*;

import static co.yixiang.yshop.module.system.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

class SmsCodeSafetyTest extends BaseDbUnitTest {
    @Resource
    private SmsCodeMapper mapper;
    private SmsCodeServiceImpl service;

    @BeforeEach
    void setUp() {
        SqlConstants.init(DbType.MYSQL);
        service = new SmsCodeServiceImpl();
        var properties = new SmsCodeProperties();
        properties.setExpireTimes(Duration.ofMinutes(5));
        ReflectionTestUtils.setField(service, "smsCodeProperties", properties);
        ReflectionTestUtils.setField(service, "smsCodeMapper", mapper);
    }

    @Test
    void olderCodeIsRejectedAfterNewCodeWasIssued() {
        insert("111111");
        insert("222222");
        var req = new SmsCodeValidateReqDTO().setMobile("13800000001").setScene(1).setCode("111111");
        var error = assertThrows(ServiceException.class, () -> service.validateSmsCode(req));
        assertEquals(SMS_CODE_NOT_CORRECT.getCode(), error.getCode());
    }

    @Test
    void simultaneousConsumersCannotBothUseSameCode() throws Exception {
        insert("123456");
        var barrier = new CyclicBarrier(2);
        var synchronizedReads = (SmsCodeMapper) Proxy.newProxyInstance(SmsCodeMapper.class.getClassLoader(),
                new Class<?>[]{SmsCodeMapper.class}, (proxy, method, args) -> {
                    var result = method.invoke(mapper, args);
                    if (method.getName().equals("selectLastByMobile")) barrier.await(5, TimeUnit.SECONDS);
                    return result;
                });
        ReflectionTestUtils.setField(service, "smsCodeMapper", synchronizedReads);
        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> consume = () -> {
                try {
                    service.useSmsCode(new SmsCodeUseReqDTO().setMobile("13800000001").setScene(1)
                            .setCode("123456").setUsedIp("127.0.0.1"));
                    return true;
                } catch (ServiceException error) {
                    assertEquals(SMS_CODE_USED.getCode(), error.getCode());
                    return false;
                }
            };
            var first = executor.submit(consume);
            var second = executor.submit(consume);
            assertNotEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertTrue(mapper.selectOne(null).getUsed());
        } finally {
            executor.shutdownNow();
        }
    }

    private void insert(String code) {
        var row = SmsCodeDO.builder().mobile("13800000001").code(code).scene(1).used(false)
                .todayIndex(1).createIp("127.0.0.1").build();
        row.setCreateTime(LocalDateTime.now());
        mapper.insert(row);
    }
}

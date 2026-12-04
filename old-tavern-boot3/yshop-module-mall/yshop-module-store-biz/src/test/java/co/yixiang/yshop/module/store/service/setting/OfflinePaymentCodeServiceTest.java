package co.yixiang.yshop.module.store.service.setting;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.store.dal.dataobject.setting.OfflinePaymentCodeDO;
import co.yixiang.yshop.module.store.dal.mysql.setting.OfflinePaymentCodeMapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 线下收款码多图存储：入参兼容单张裸 URL 与 JSON 数组，统一归一化为 JSON 数组。 */
class OfflinePaymentCodeServiceTest {
    private final OfflinePaymentCodeMapper mapper = mock(OfflinePaymentCodeMapper.class);
    private final OfflinePaymentCodeService service = new OfflinePaymentCodeService(mapper);

    private OfflinePaymentCodeDO savedOnUpdate() {
        OfflinePaymentCodeDO existing = new OfflinePaymentCodeDO();
        existing.setId(1L);
        existing.setShopId(7L);
        when(mapper.selectOne(ArgumentMatchers.<SFunction<OfflinePaymentCodeDO, ?>>any(), any())).thenReturn(existing);
        return existing;
    }

    @Test
    void saveBareUrlStoresJsonArray() {
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(new LoginUser().setShopId(null));
            savedOnUpdate();
            service.save(7L, "https://pay.example.com/qr.png");
            ArgumentCaptor<OfflinePaymentCodeDO> captor = ArgumentCaptor.forClass(OfflinePaymentCodeDO.class);
            verify(mapper).updateById(captor.capture());
            assertEquals("[\"https://pay.example.com/qr.png\"]", captor.getValue().getCodeUrl());
        }
    }

    @Test
    void saveJsonArrayKeepsOrderAndDeduplicates() {
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(new LoginUser().setShopId(null));
            savedOnUpdate();
            service.save(7L, "[\"https://a.png\", \"https://b.png\", \"https://a.png\"]");
            ArgumentCaptor<OfflinePaymentCodeDO> captor = ArgumentCaptor.forClass(OfflinePaymentCodeDO.class);
            verify(mapper).updateById(captor.capture());
            assertEquals("[\"https://a.png\",\"https://b.png\"]", captor.getValue().getCodeUrl());
        }
    }

    @Test
    void saveAcceptsMoreThanFiveCodes() {
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(new LoginUser().setShopId(null));
            savedOnUpdate();
            String json = List.of("1", "2", "3", "4", "5", "6").stream()
                    .map(i -> "\"https://" + i + ".png\"")
                    .collect(java.util.stream.Collectors.joining(",", "[", "]"));
            service.save(7L, json);
            ArgumentCaptor<OfflinePaymentCodeDO> captor = ArgumentCaptor.forClass(OfflinePaymentCodeDO.class);
            verify(mapper).updateById(captor.capture());
            assertEquals(json, captor.getValue().getCodeUrl());
        }
    }

    @Test
    void saveRejectsInvalidJsonArray() {
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(new LoginUser().setShopId(null));
            savedOnUpdate();
            assertThrows(ServiceException.class, () -> service.save(7L, "[broken-json"));
            verify(mapper, never()).updateById(any(OfflinePaymentCodeDO.class));
        }
    }

    @Test
    void saveBlankClearsCodes() {
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(new LoginUser().setShopId(null));
            savedOnUpdate();
            service.save(7L, "   ");
            ArgumentCaptor<OfflinePaymentCodeDO> captor = ArgumentCaptor.forClass(OfflinePaymentCodeDO.class);
            verify(mapper).updateById(captor.capture());
            assertEquals("", captor.getValue().getCodeUrl());
        }
    }

    @Test
    void getCodeReturnsRawStoredValue() {
        OfflinePaymentCodeDO existing = new OfflinePaymentCodeDO();
        existing.setCodeUrl("[\"https://a.png\",\"https://b.png\"]");
        when(mapper.selectOne(ArgumentMatchers.<SFunction<OfflinePaymentCodeDO, ?>>any(), any())).thenReturn(existing);
        assertEquals("[\"https://a.png\",\"https://b.png\"]", service.getCode(7L));
        when(mapper.selectOne(ArgumentMatchers.<SFunction<OfflinePaymentCodeDO, ?>>any(), any())).thenReturn(null);
        assertEquals("", service.getCode(8L));
    }
}

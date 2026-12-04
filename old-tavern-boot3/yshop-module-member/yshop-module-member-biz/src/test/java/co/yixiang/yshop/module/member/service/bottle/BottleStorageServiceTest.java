package co.yixiang.yshop.module.member.service.bottle;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.member.dal.dataobject.bottle.*;
import co.yixiang.yshop.module.member.dal.mysql.bottle.*;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BottleStorageServiceTest {
    @InjectMocks private BottleStorageService service;
    @Mock private BottleStorageMapper storage;
    @Mock private BottleWithdrawalMapper withdrawals;
    @Mock private MemberUserMapper members;
    @Mock private ProductThumbnailApi thumbnails;

    private BottleStorageDO item(LocalDateTime expiry, int remaining) {
        BottleStorageDO item = new BottleStorageDO();
        item.setId(3L); item.setMemberId(2L); item.setExpireTime(expiry); item.setRemainingQuantity(remaining);
        return item;
    }
    private BottleStorageService.Withdraw request(long member, int quantity) {
        return new BottleStorageService.Withdraw(member, 3L, quantity, "request_123");
    }
    @Test void rejectsWrongMemberBeforeAnyWrite() {
        when(storage.selectForUpdate(3L)).thenReturn(item(LocalDateTime.now().plusHours(1), 2));
        assertThrows(ServiceException.class, () -> service.withdraw(request(4L, 1), 9L));
        verify(storage, never()).updateById(any()); verify(withdrawals, never()).insert(any(BottleWithdrawalDO.class));
    }
    @Test void rejectsExpiredAndExcessiveWithdrawal() {
        when(storage.selectForUpdate(3L)).thenReturn(item(LocalDateTime.now().minusSeconds(1), 2), item(LocalDateTime.now().plusHours(1), 2));
        assertThrows(ServiceException.class, () -> service.withdraw(request(2L, 1), 9L));
        assertThrows(ServiceException.class, () -> service.withdraw(request(2L, 3), 9L));
        verify(storage, never()).updateById(any()); verify(withdrawals, never()).insert(any(BottleWithdrawalDO.class));
    }
    @Test void withdrawWritesMatchingQuantityAndAudit() {
        BottleStorageDO item = item(LocalDateTime.now().plusHours(1), 3);
        when(storage.selectForUpdate(3L)).thenReturn(item);
        service.withdraw(request(2L, 2), 9L);
        assertEquals(1, item.getRemainingQuantity());
        ArgumentCaptor<BottleWithdrawalDO> log = ArgumentCaptor.forClass(BottleWithdrawalDO.class);
        verify(withdrawals).insert(log.capture());
        assertEquals(2, log.getValue().getQuantity()); assertEquals(9L, log.getValue().getOperatorId());
        assertEquals(2L, log.getValue().getMemberId()); verify(storage).updateById(item);
    }
    @Test void rejectsSearchWildcards() {
        assertThrows(ServiceException.class, () -> service.search("%"));
        verifyNoInteractions(members);
    }
    @Test void expiryBoundaryIncludesExactHour() {
        LocalDateTime expiry = LocalDateTime.of(2030, 1, 1, 12, 0);
        assertFalse(BottleStorageService.isExpired(expiry, expiry.minusNanos(1)));
        assertTrue(BottleStorageService.isExpired(expiry, expiry));
        assertTrue(BottleStorageService.isExpired(expiry, expiry.plusNanos(1)));
    }
    @Test void photoAndRemarkAreMandatory() {
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var missing = new BottleStorageService.Create(2L, "酒", "700ml", " ", 1,
                    "2030-01-01 12:00", " ", "request_123");
            var fields = validator.validate(missing).stream().map(v -> v.getPropertyPath().toString()).toList();
            assertTrue(fields.contains("photo"));
            assertTrue(fields.contains("remark"));
        }
    }
    @Test void photoRequiresOwner() {
        BottleStorageDO item = item(LocalDateTime.now().plusHours(1), 1);
        item.setPhoto("photo");
        when(storage.selectById(3L)).thenReturn(item);
        assertNull(service.photo(4L, 3L));
        verifyNoInteractions(thumbnails);
        when(thumbnails.get("photo")).thenReturn(new byte[]{1});
        assertArrayEquals(new byte[]{1}, service.photo(2L, 3L));
    }
}

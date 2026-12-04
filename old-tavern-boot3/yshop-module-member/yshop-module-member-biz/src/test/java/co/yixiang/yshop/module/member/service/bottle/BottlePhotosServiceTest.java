package co.yixiang.yshop.module.member.service.bottle;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.infra.api.file.BottlePhotoApi;
import co.yixiang.yshop.module.member.dal.dataobject.bottle.*;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.bottle.*;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BottlePhotosServiceTest {
    @InjectMocks private BottlePhotosService service;
    @Mock private BottleStorageMapper storage;
    @Mock private BottlePhotoMapper photos;
    @Mock private MemberUserMapper members;
    @Mock private BottlePhotoApi files;

    @Test void createsAllPhotosInOrderAndRequiresValidImages() {
        when(members.selectById(14L)).thenReturn(MemberUserDO.builder().id(14L).build());
        when(files.thumbnail(anyString())).thenReturn(new byte[]{1});
        doAnswer(call -> { ((BottleStorageDO) call.getArgument(0)).setId(3L); return 1; }).when(storage).insert(any(BottleStorageDO.class));
        String expiry = LocalDateTime.now().plusDays(1).withMinute(0).format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm"));
        var request = new BottlePhotosService.Create(14L, "酒", "700ml", List.of("a.JPG", "b.png", "c"), 2, expiry, "备注", "request_123");
        assertEquals(3L, service.create(request, 9L));
        var captured = ArgumentCaptor.forClass(BottlePhotoDO.class);
        verify(photos, times(3)).insert(captured.capture());
        assertEquals(List.of(0,1,2), captured.getAllValues().stream().map(BottlePhotoDO::getPosition).toList());
        assertEquals(List.of("a.JPG", "b.png", "c"), captured.getAllValues().stream().map(BottlePhotoDO::getPhoto).toList());
    }
    @Test void rejectsOtherMemberAndOtherStoragePhoto() {
        var item = new BottleStorageDO(); item.setId(3L); item.setMemberId(14L);
        when(storage.selectById(3L)).thenReturn(item);
        assertThrows(ServiceException.class, () -> service.customerPhotoIds(25L, 3L));
        var other = new BottlePhotoDO(); other.setId(8L); other.setStorageId(4L);
        when(photos.selectById(8L)).thenReturn(other);
        assertNull(service.customerPhoto(14L, 3L, 8L));
        verifyNoInteractions(files);
    }
    @Test void readsLegacySinglePhoto() {
        var item = new BottleStorageDO(); item.setId(3L); item.setMemberId(14L); item.setPhoto("legacy");
        when(storage.selectById(3L)).thenReturn(item);
        when(photos.selectList(any(Wrapper.class))).thenReturn(List.of());
        when(files.thumbnail("legacy")).thenReturn(new byte[]{1});
        assertEquals(List.of(0L), service.customerPhotoIds(14L, 3L));
        assertArrayEquals(new byte[]{1}, service.customerPhoto(14L, 3L, 0L));
    }
    @Test void rejectsUnreadablePhotoBeforeWriting() {
        when(members.selectById(14L)).thenReturn(MemberUserDO.builder().id(14L).build());
        when(files.thumbnail("bad")).thenReturn(null);
        String expiry = LocalDateTime.now().plusDays(1).withMinute(0).format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm"));
        var request = new BottlePhotosService.Create(14L, "酒", "700ml", List.of("bad"), 2, expiry, "备注", "request_123");
        assertThrows(ServiceException.class, () -> service.create(request, 9L));
        verify(storage, never()).insert(any(BottleStorageDO.class));
        verify(photos, never()).insert(any(BottlePhotoDO.class));
    }
}

package co.yixiang.yshop.module.infra.service.file;

import cn.hutool.crypto.digest.DigestUtil;
import co.yixiang.yshop.module.infra.dal.dataobject.file.FileContentDO;
import co.yixiang.yshop.module.infra.dal.mysql.file.FileContentMapper;
import co.yixiang.yshop.module.infra.dal.mysql.file.ProductThumbnailLockMapper;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProductThumbnailServiceTest {
    private final ProductThumbnailLockMapper locks = mock(ProductThumbnailLockMapper.class);
    private final FileContentMapper files = mock(FileContentMapper.class);
    private final ProductThumbnailService service = new ProductThumbnailService(locks, files);

    @Test
    void createsOnceForVerifiedDatabaseImage() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(800, 400, BufferedImage.TYPE_INT_RGB), "jpg", out);
        byte[] original = out.toByteArray();
        String name = DigestUtil.sha256Hex(original) + ".jpg";
        String path = "product-thumbnails/v1/" + name + "/42";
        when(locks.lockStorage(4L)).thenReturn(1);
        when(locks.latestFileId(4L, name)).thenReturn("42");
        when(files.selectListByConfigIdAndPath(4L, name)).thenReturn(List.of(new FileContentDO().setContent(original)));
        when(files.selectListByConfigIdAndPath(4L, path)).thenReturn(List.of(), List.of(new FileContentDO()));
        assertTrue(service.prepare(4L, name));
        assertTrue(service.prepare(4L, name));
        verify(files, times(1)).insert(any(FileContentDO.class));
    }

    @Test
    void rejectsChangedContentAndNonDatabaseStorage() throws Exception {
        String name = "0".repeat(64) + ".jpg";
        when(locks.lockStorage(4L)).thenReturn(1);
        when(locks.latestFileId(4L, name)).thenReturn("42");
        when(files.selectListByConfigIdAndPath(4L, name)).thenReturn(List.of(new FileContentDO().setContent(new byte[]{1})));
        assertFalse(service.prepare(4L, name));
        when(locks.lockStorage(4L)).thenReturn(10);
        assertFalse(service.prepare(4L, name));
        verify(files, never()).insert(any(FileContentDO.class));
    }

    @Test
    void refusesUnrecognizedPathsAndMissingImages() {
        assertNull(service.get(4L, "../private.jpg"));
        assertNull(service.get(4L, "0".repeat(64) + ".png"));
    }

    @Test
    void readsOnlyThumbnailForLatestFileRecord() {
        String name = "a".repeat(64) + ".jpg";
        when(locks.latestFileId(4L, name)).thenReturn("42", "43");
        when(files.selectListByConfigIdAndPath(4L, "product-thumbnails/v1/" + name + "/42"))
                .thenReturn(List.of(new FileContentDO().setContent(new byte[]{1})));
        assertArrayEquals(new byte[]{1}, service.get(4L, name));
        assertNull(service.get(4L, name));
    }
}

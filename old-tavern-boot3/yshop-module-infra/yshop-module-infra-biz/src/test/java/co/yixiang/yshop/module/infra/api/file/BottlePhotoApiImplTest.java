package co.yixiang.yshop.module.infra.api.file;

import co.yixiang.yshop.module.infra.dal.dataobject.file.FileDO;
import co.yixiang.yshop.module.infra.dal.mysql.file.FileMapper;
import co.yixiang.yshop.module.infra.service.file.FileService;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BottlePhotoApiImplTest {
    @Test void detectsActualContentInsteadOfFilenameExtension() throws Exception {
        var mapper = mock(FileMapper.class); var files = mock(FileService.class);
        var api = new BottlePhotoApiImpl(); ReflectionTestUtils.setField(api, "files", mapper); ReflectionTestUtils.setField(api, "fileService", files);
        var bytes = new ByteArrayOutputStream(); ImageIO.write(new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB), "png", bytes);
        var file = FileDO.builder().url("photo.JPG").path("photo.JPG").configId(4L).size(bytes.size()).build();
        when(mapper.selectOne(any(Wrapper.class))).thenReturn(file);
        when(files.getFileContent(4L, "photo.JPG")).thenReturn(bytes.toByteArray());
        byte[] thumbnail = api.thumbnail("photo.JPG");
        assertNotNull(thumbnail); assertEquals((byte) 0x89, thumbnail[0]);
        assertNull(api.thumbnail("different.JPG"));
    }
}

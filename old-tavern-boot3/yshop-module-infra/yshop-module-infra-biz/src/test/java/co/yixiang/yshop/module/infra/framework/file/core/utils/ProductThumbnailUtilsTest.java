package co.yixiang.yshop.module.infra.framework.file.core.utils;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.awt.Color;

import static org.junit.jupiter.api.Assertions.*;

class ProductThumbnailUtilsTest {

    @Test
    void scalesJpegWithoutChangingAspectRatio() throws Exception {
        byte[] result = ProductThumbnailUtils.create(image(800, 400, "jpeg"));
        BufferedImage thumbnail = ImageIO.read(new ByteArrayInputStream(result));
        assertEquals(400, thumbnail.getWidth());
        assertEquals(200, thumbnail.getHeight());
    }

    @Test
    void retainsTransparencyAndDoesNotEnlargePng() throws Exception {
        byte[] result = ProductThumbnailUtils.create(image(10, 20, "png"));
        BufferedImage thumbnail = ImageIO.read(new ByteArrayInputStream(result));
        assertEquals(10, thumbnail.getWidth());
        assertEquals(20, thumbnail.getHeight());
        assertEquals(0, thumbnail.getRGB(0, 0) >>> 24);
    }

    @Test
    void rejectsUnsupportedContent() throws Exception {
        assertNull(ProductThumbnailUtils.create(new byte[]{1, 2, 3}));
        assertNull(ProductThumbnailUtils.create(image(10, 10, "gif")));
    }

    @Test
    void rotatesPhonePhotosUsingExifOrientation() throws Exception {
        BufferedImage image = new BufferedImage(80, 40, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 40; y++) for (int x = 0; x < 80; x++) {
            image.setRGB(x, y, x < 40 ? Color.RED.getRGB() : Color.BLUE.getRGB());
        }
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", jpeg);
        byte[] source = jpeg.toByteArray();
        byte[] exif = { (byte) 0xff, (byte) 0xe1, 0, 34, 'E', 'x', 'i', 'f', 0, 0,
                'I', 'I', 42, 0, 8, 0, 0, 0, 1, 0, 18, 1, 3, 0, 1, 0, 0, 0,
                6, 0, 0, 0, 0, 0, 0, 0 };
        ByteArrayOutputStream withExif = new ByteArrayOutputStream();
        withExif.write(source, 0, 2);
        withExif.write(exif);
        withExif.write(source, 2, source.length - 2);
        BufferedImage result = ImageIO.read(new ByteArrayInputStream(ProductThumbnailUtils.create(withExif.toByteArray())));
        assertEquals(40, result.getWidth());
        assertEquals(80, result.getHeight());
        assertTrue(new Color(result.getRGB(20, 10)).getRed() > 200);
        assertTrue(new Color(result.getRGB(20, 70)).getBlue() > 200);
    }

    private static byte[] image(int width, int height, String format) throws Exception {
        BufferedImage image = new BufferedImage(width, height,
                "png".equals(format) ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, format, output));
        return output.toByteArray();
    }
}

package co.yixiang.yshop.module.infra.framework.file.core.utils;

import com.drew.imaging.ImageMetadataReader;
import com.drew.imaging.ImageProcessingException;
import com.drew.metadata.exif.ExifIFD0Directory;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

/** 商品列表缩略图处理。 */
public final class ProductThumbnailUtils {

    private static final int MAX_EDGE = 400;
    private static final long MAX_PIXELS = 25_000_000L;

    private ProductThumbnailUtils() {
    }

    public static byte[] create(byte[] original) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(original))) {
            if (input == null) {
                return null;
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (!"JPEG".equalsIgnoreCase(format) && !"PNG".equalsIgnoreCase(format)) {
                    return null;
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if ((long) width * height > MAX_PIXELS) {
                    return null;
                }
                BufferedImage source = reader.read(0);
                double scale = Math.min(1.0, (double) MAX_EDGE / Math.max(width, height));
                int targetWidth = Math.max(1, (int) Math.round(width * scale));
                int targetHeight = Math.max(1, (int) Math.round(height * scale));
                boolean png = "PNG".equalsIgnoreCase(format);
                BufferedImage target = new BufferedImage(targetWidth, targetHeight,
                        png ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = target.createGraphics();
                try {
                    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
                } finally {
                    graphics.dispose();
                }
                if (!png) {
                    target = orient(target, original);
                }
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                return ImageIO.write(target, png ? "png" : "jpeg", output) ? output.toByteArray() : null;
            } finally {
                reader.dispose();
            }
        }
    }

    private static BufferedImage orient(BufferedImage image, byte[] original) throws IOException {
        int orientation = 1;
        try {
            ExifIFD0Directory exif = ImageMetadataReader.readMetadata(new ByteArrayInputStream(original))
                    .getFirstDirectoryOfType(ExifIFD0Directory.class);
            if (exif != null && exif.getInteger(ExifIFD0Directory.TAG_ORIENTATION) != null) {
                orientation = exif.getInteger(ExifIFD0Directory.TAG_ORIENTATION);
            }
        } catch (ImageProcessingException e) {
            throw new IOException("无法读取图片方向", e);
        }
        if (orientation < 2 || orientation > 8) return image;
        int width = image.getWidth(), height = image.getHeight();
        BufferedImage result = new BufferedImage(orientation >= 5 ? height : width,
                orientation >= 5 ? width : height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int dx = switch (orientation) {
                    case 2, 3 -> width - 1 - x;
                    case 5, 8 -> y;
                    case 6, 7 -> height - 1 - y;
                    default -> x;
                };
                int dy = switch (orientation) {
                    case 3, 4 -> height - 1 - y;
                    case 5, 6 -> x;
                    case 7, 8 -> width - 1 - x;
                    default -> y;
                };
                result.setRGB(dx, dy, image.getRGB(x, y));
            }
        }
        return result;
    }

}

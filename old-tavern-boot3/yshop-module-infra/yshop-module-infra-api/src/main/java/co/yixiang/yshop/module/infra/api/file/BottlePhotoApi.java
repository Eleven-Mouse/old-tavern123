package co.yixiang.yshop.module.infra.api.file;

/** 读取已登记文件并生成用于存酒展示的图片。 */
public interface BottlePhotoApi {
    byte[] thumbnail(String url);
}

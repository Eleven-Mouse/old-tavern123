package co.yixiang.yshop.module.infra.api.file;

import java.io.IOException;

public interface ProductThumbnailApi {

    boolean prepare(String imageUrl) throws IOException;

    byte[] get(String imageUrl);
}

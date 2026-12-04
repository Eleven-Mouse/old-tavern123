package co.yixiang.yshop.module.score.service.scoreproduct;

import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.score.dal.dataobject.scoreproduct.ScoreProductDO;
import co.yixiang.yshop.module.score.dal.mysql.scoreproduct.ScoreProductMapper;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.util.regex.Pattern;

@Service
public class OfflineGiftThumbnailService {
    private static final Pattern NAME = Pattern.compile("[0-9a-f]{64}\\.(jpg|jpeg|png)");
    private final ScoreProductMapper products;
    private final ProductThumbnailApi thumbnails;
    public OfflineGiftThumbnailService(ScoreProductMapper products, ProductThumbnailApi thumbnails) {
        this.products = products;
        this.thumbnails = thumbnails;
    }
    public boolean prepare(Long id) throws IOException {
        ScoreProductDO product = visible(id);
        return product != null && thumbnails.prepare(product.getImage());
    }
    public byte[] get(Long id, String name) {
        if (name == null || !NAME.matcher(name).matches()) return null;
        ScoreProductDO product = visible(id);
        if (product == null || product.getImage() == null || !product.getImage().endsWith("/get/" + name)) return null;
        return thumbnails.get(product.getImage());
    }
    private ScoreProductDO visible(Long id) {
        if (id == null) return null;
        ScoreProductDO product = products.selectById(id);
        return product != null && Integer.valueOf(1).equals(product.getIsSwitch()) ? product : null;
    }
}

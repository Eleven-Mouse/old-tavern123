package co.yixiang.yshop.module.product.service.storeproduct;

import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.dal.mysql.storeproduct.StoreProductMapper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Arrays;
import java.util.regex.Pattern;

@Service
public class ProductGalleryThumbnailService {
    private static final Pattern NAME = Pattern.compile("[0-9a-f]{64}\\.(jpg|jpeg|png)");
    private final StoreProductMapper products;
    private final ProductThumbnailApi thumbnails;

    public ProductGalleryThumbnailService(StoreProductMapper products, ProductThumbnailApi thumbnails) {
        this.products = products;
        this.thumbnails = thumbnails;
    }

    public boolean prepare(Long productId) throws IOException {
        StoreProductDO product = visible(productId);
        if (product == null || product.getSliderImage() == null) return false;
        boolean found = false;
        boolean allPrepared = true;
        for (String url : product.getSliderImage().split(",")) {
            if (!url.isBlank()) {
                found = true;
                if (!thumbnails.prepare(url.trim())) allPrepared = false;
            }
        }
        return found && allPrepared;
    }

    public byte[] get(Long productId, String name) {
        if (name == null || !NAME.matcher(name).matches()) return null;
        StoreProductDO product = visible(productId);
        if (product == null || product.getSliderImage() == null) return null;
        return Arrays.stream(product.getSliderImage().split(","))
                .map(String::trim).filter(url -> url.endsWith("/get/" + name))
                .map(thumbnails::get).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private StoreProductDO visible(Long id) {
        if (id == null) return null;
        StoreProductDO product = products.selectById(id);
        return product != null && Integer.valueOf(1).equals(product.getIsShow()) ? product : null;
    }
}

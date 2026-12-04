package co.yixiang.yshop.module.product.service.storeproduct;

import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.product.dal.dataobject.storeproduct.StoreProductDO;
import co.yixiang.yshop.module.product.dal.mysql.storeproduct.StoreProductMapper;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

@Service("storeProductThumbnailService")
public class ProductThumbnailService {

    private final StoreProductMapper products;
    private final ProductThumbnailApi thumbnails;
    private final Cache<String, byte[]> cache = CacheBuilder.newBuilder()
            .maximumWeight(32L * 1024 * 1024)
            .weigher((String key, byte[] value) -> value.length)
            .expireAfterWrite(1, TimeUnit.MINUTES).build();
    private static final Pattern NAME = Pattern.compile("[0-9a-f]{64}\\.(jpg|jpeg|png)");

    public ProductThumbnailService(StoreProductMapper products, ProductThumbnailApi thumbnails) {
        this.products = products;
        this.thumbnails = thumbnails;
    }

    public boolean prepare(Long productId) throws IOException {
        StoreProductDO product = publicProduct(productId);
        return product != null && thumbnails.prepare(product.getImage());
    }

    public byte[] get(Long productId, String imageUrl) {
        StoreProductDO product = publicProduct(productId);
        if (product == null || imageUrl == null || !imageUrl.equals(product.getImage())) return null;
        return thumbnails.get(imageUrl);
    }

    public byte[] getByName(Long productId, String name) {
        if (name == null || !NAME.matcher(name).matches()) return null;
        StoreProductDO product = publicProduct(productId);
        if (product == null || product.getImage() == null || !product.getImage().endsWith("/get/" + name)) return null;
        String url = product.getImage();
        byte[] result = cache.getIfPresent(url);
        if (result == null) {
            result = thumbnails.get(url);
            if (result != null) cache.put(url, result);
        }
        return result;
    }

    private StoreProductDO publicProduct(Long productId) {
        if (productId == null) return null;
        StoreProductDO product = products.selectById(productId);
        return product != null && Integer.valueOf(1).equals(product.getIsShow()) ? product : null;
    }
}

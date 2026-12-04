package co.yixiang.yshop.module.product.service.category;

import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import co.yixiang.yshop.module.product.dal.dataobject.category.ProductCategoryDO;
import co.yixiang.yshop.module.product.dal.mysql.category.ProductCategoryMapper;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.util.regex.Pattern;

@Service
public class CategoryThumbnailService {
    private static final Pattern NAME = Pattern.compile("[0-9a-f]{64}\\.(jpg|jpeg|png)");
    private final ProductCategoryMapper categories;
    private final ProductThumbnailApi images;
    public CategoryThumbnailService(ProductCategoryMapper categories, ProductThumbnailApi images) {
        this.categories = categories; this.images = images;
    }
    public boolean prepare(Long id) throws IOException {
        ProductCategoryDO category = visible(id);
        return category != null && images.prepare(category.getPicUrl());
    }
    public byte[] get(Long id, String name) {
        if (name == null || !NAME.matcher(name).matches()) return null;
        ProductCategoryDO category = visible(id);
        if (category == null || category.getPicUrl() == null || !category.getPicUrl().endsWith("/get/" + name)) return null;
        return images.get(category.getPicUrl());
    }
    private ProductCategoryDO visible(Long id) {
        if (id == null) return null;
        ProductCategoryDO category = categories.selectById(id);
        return category != null && Integer.valueOf(0).equals(category.getStatus()) ? category : null;
    }
}

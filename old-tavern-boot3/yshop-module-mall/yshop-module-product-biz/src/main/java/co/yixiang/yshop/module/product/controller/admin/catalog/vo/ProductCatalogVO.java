package co.yixiang.yshop.module.product.controller.admin.catalog.vo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

public class ProductCatalogVO {
    @Data
    public static class Detail {
        private Long id;
        private String storeName;
        private String shopName;
        private Integer isShow;
        private BigDecimal price;
        private BigDecimal cost;
        private String image;
        private List<String> finishedImages;
        private List<String> ingredientImages;
        private List<String> processImages;
        private List<String> tags;
        private List<Sku> skus;
    }

    @Data
    public static class Sku {
        private Long id;
        private String sku;
        private BigDecimal price;
        private BigDecimal cost;
    }

    @Data
    public static class Images {
        @NotNull @Positive
        private Long id;
        @NotBlank @Size(max = 255)
        private String image;
        @NotEmpty @Size(max = 5)
        private List<@NotBlank @Size(max = 255) String> finishedImages;
        @NotNull @Size(max = 9)
        private List<@NotBlank @Size(max = 255) String> ingredientImages;
        @NotNull @Size(max = 9)
        private List<@NotBlank @Size(max = 255) String> processImages;
    }

    @Data
    public static class Tags {
        @NotNull @Positive
        private Long id;
        @NotNull @Size(max = 4)
        private List<@NotNull @Pattern(regexp = "招牌|新品|高毛利|限时特调") String> tags;
    }

    @Data
    public static class Costs {
        @NotNull @Positive
        private Long id;
        @NotEmpty @Valid
        private List<@NotNull Cost> skus;
    }

    @Data
    public static class Cost {
        @NotNull @Positive
        private Long id;
        @NotNull @DecimalMin("0.00") @Digits(integer = 6, fraction = 2)
        private BigDecimal cost;
    }
}


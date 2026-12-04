package co.yixiang.yshop.module.product.controller.admin.preparation;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.product.service.storeproduct.ProductPreparationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/product/preparation")
@RequiredArgsConstructor
public class ProductPreparationController {
    private final ProductPreparationService service;
    @Data public static class Materials {
        @NotNull @Positive private Long productId;
        @NotNull @Size(max = 500) private String ingredients;
        @NotNull @Size(max = 9) private List<@NotBlank @Size(max = 255) String> ingredientImages;
        @NotNull @Size(max = 9) private List<@NotBlank @Size(max = 255) String> processImages;
        @NotNull @Size(max = 4000) private String steps;
    }
    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPermission('shop:store-product:query')")
    public CommonResult<Materials> get(@PathVariable Long id) { return success(service.get(id)); }

    @PutMapping
    @PreAuthorize("@ss.hasPermission('shop:store-product:update')")
    public CommonResult<Boolean> save(@Valid @RequestBody Materials req) { service.save(req); return success(true); }
}


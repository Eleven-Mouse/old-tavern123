package co.yixiang.yshop.module.order.controller.app.production;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class ProductionRequest {
    @NotNull @Positive private Long itemId;
    @NotNull @Positive private Integer quantity;
    @NotBlank @Pattern(regexp = "START|READY") private String action;
    @NotNull @Min(0) private Integer expectedVersion;
    @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9-]+") private String requestId;
}


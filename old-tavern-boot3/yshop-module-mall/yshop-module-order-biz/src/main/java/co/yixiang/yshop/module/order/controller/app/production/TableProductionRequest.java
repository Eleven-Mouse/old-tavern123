package co.yixiang.yshop.module.order.controller.app.production;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class TableProductionRequest {
    @NotBlank @Pattern(regexp = "START|READY") private String action;
    @NotNull @Positive private Long businessSessionId;
    @NotBlank @Pattern(regexp = "[a-f0-9]{64}") private String contextRevision;
    @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9-]+") private String requestId;
}

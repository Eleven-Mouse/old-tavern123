package co.yixiang.yshop.module.order.controller.app.production;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class TableServingRequest {
    @NotNull @Positive private Long businessSessionId;
    @NotBlank @Pattern(regexp = "[a-f0-9]{64}") private String contextRevision;
    @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9-]+") private String requestId;
}

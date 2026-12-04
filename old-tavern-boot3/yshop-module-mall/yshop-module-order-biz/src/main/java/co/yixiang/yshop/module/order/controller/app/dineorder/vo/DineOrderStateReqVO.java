package co.yixiang.yshop.module.order.controller.app.dineorder.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DineOrderStateReqVO {
    @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED) private Integer targetState;
    @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED) private Integer expectedVersion;
    @NotBlank @Schema(requiredMode = Schema.RequiredMode.REQUIRED) private String requestId;
    @Schema(description = "取消或退单原因") private String reason;
}

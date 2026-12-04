package co.yixiang.yshop.module.store.controller.app.table.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "员工 APP - 清台 Request VO")
@Data
public class StaffTableClearReqVO {

    @Schema(description = "桌台id", example = "1")
    @NotNull(message = "桌台id不能为空")
    private Long tableId;

    @Schema(description = "原因（可选，记录操作日志）")
    private String reason;

}

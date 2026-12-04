package co.yixiang.yshop.module.store.controller.admin.table.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import jakarta.validation.constraints.NotNull;

@Schema(description = "管理后台 - 桌台管理更新 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class TableUpdateReqVO extends TableBaseVO {

    @Schema(description = "桌台id", example = "1")
    @NotNull(message = "桌台id不能为空")
    private Long id;

}

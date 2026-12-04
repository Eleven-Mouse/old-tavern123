package co.yixiang.yshop.module.store.controller.admin.table.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotNull;

/**
 * 桌台操作（换桌/并桌/分桌/清台）Request VO
 *
 * @author yshop
 */
@Schema(description = "管理后台 - 桌台操作 Request VO")
@Data
public class TableOperateReqVO {

    @Schema(description = "操作：2换桌/3并桌/4分桌/5清台", example = "2")
    @NotNull(message = "操作类型不能为空")
    private Integer action;

    @Schema(description = "桌台id（换桌/并桌/分桌的目标桌，清台的桌）", example = "1")
    @NotNull(message = "桌台id不能为空")
    private Long tableId;

    @Schema(description = "源桌id（换桌/并桌/分桌时必填）", example = "2")
    private Long fromTableId;

    @Schema(description = "关联订单id（换桌/分桌指定订单时使用）", example = "1024")
    private Long orderId;

    @Schema(description = "原因")
    private String reason;

}

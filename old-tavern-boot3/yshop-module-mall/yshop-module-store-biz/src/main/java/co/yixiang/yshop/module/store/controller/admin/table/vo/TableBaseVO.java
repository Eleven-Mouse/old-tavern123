package co.yixiang.yshop.module.store.controller.admin.table.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * 桌台管理 Base VO
 *
 * @author yshop
 */
@Schema(description = "管理后台 - 桌台管理基础 Request VO")
@Data
public class TableBaseVO {

    @Schema(description = "门店id（单店默认 1）", example = "1")
    @NotNull(message = "门店id不能为空")
    private Long shopId;

    @Schema(description = "桌号，区域字母+序号：A01/A02/B01", example = "A01")
    @NotBlank(message = "桌号不能为空")
    @Pattern(regexp = "^[A-Za-z]\\d{2}$", message = "桌号格式为区域字母+两位序号，如 A01")
    private String tableCode;

    @Schema(description = "区域名", example = "大厅")
    private String areaName;

    @Schema(description = "排序")
    private Integer sort;

    @Schema(description = "备注")
    private String remark;

}

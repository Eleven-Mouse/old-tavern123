package co.yixiang.yshop.module.store.controller.admin.table.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import co.yixiang.yshop.framework.common.pojo.PageParam;

@Schema(description = "管理后台 - 桌台管理分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class TablePageReqVO extends PageParam {

    @Schema(description = "门店id（不传查全部）", example = "1")
    private Long shopId;

    @Schema(description = "区域名", example = "大厅")
    private String areaName;

    @Schema(description = "状态：0空台/1已开台/2已下单/3制作中/4已出品部分上桌/5待结账/6已结账", example = "0")
    private Integer status;

}

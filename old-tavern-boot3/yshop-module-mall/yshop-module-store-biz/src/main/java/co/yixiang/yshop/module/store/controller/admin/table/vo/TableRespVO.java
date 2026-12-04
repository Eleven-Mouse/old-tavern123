package co.yixiang.yshop.module.store.controller.admin.table.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 桌台管理 Response VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class TableRespVO extends TableBaseVO {

    @Schema(description = "桌台id", example = "1")
    private Long id;

    @Schema(description = "桌码令牌")
    private String qrToken;

    @Schema(description = "状态：0空台/1已开台/2已下单/3制作中/4已出品部分上桌/5待结账/6已结账", example = "0")
    private Integer status;

    @Schema(description = "当前关联订单id（空台为 null）", example = "1024")
    private Long currentOrderId;

    @Schema(description = "开台时间")
    private LocalDateTime openedTime;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}

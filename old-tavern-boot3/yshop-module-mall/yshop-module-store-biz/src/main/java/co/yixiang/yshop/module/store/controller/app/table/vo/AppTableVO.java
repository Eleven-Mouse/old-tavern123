package co.yixiang.yshop.module.store.controller.app.table.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户 APP - 桌台信息 VO（扫码/列表共用）
 *
 * @author yshop
 */
@Schema(description = "用户 APP - 桌台信息 Response VO")
@Data
public class AppTableVO {

    @Schema(description = "门店 id", example = "1")
    private Long shopId;

    @Schema(description = "桌台id", example = "1")
    private Long tableId;

    @Schema(description = "桌号", example = "A03")
    private String tableCode;

    @Schema(description = "区域名", example = "大厅")
    private String areaName;

    @Schema(description = "状态：0空台/1已开台/2已下单/3制作中/4已出品部分上桌/5待结账/6已结账", example = "1")
    private Integer status;

    @Schema(description = "当前关联订单id（空台为 null）")
    private Long currentOrderId;

    @Schema(description = "开台时间")
    private LocalDateTime openedTime;

    @Schema(description = "并桌后本桌业务会话挂靠的主桌桌号（未并桌为 null）", example = "A06")
    private String mergedIntoTableCode;

    @Schema(description = "并桌后本桌业务会话挂靠的主桌 id（未并桌为 null）", example = "6")
    private Long mergedIntoTableId;

    @Schema(description = "扫码后取得的短期桌台会话令牌，仅用于当前桌台下单")
    private String sessionToken;

}

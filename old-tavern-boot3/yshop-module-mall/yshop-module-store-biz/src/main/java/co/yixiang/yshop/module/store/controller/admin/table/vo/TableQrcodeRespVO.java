package co.yixiang.yshop.module.store.controller.admin.table.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 桌码 Response VO
 *
 * @author yshop
 */
@Schema(description = "管理后台 - 桌码 Response VO")
@Data
public class TableQrcodeRespVO {

    @Schema(description = "桌台id", example = "1")
    private Long tableId;

    @Schema(description = "桌号", example = "A01")
    private String tableCode;

    @Schema(description = "区域名", example = "大厅")
    private String areaName;

    @Schema(description = "桌码令牌")
    private String qrToken;

    @Schema(description = "桌码图片（PNG base64，未配置小程序时为空，前端用 H5 链接降级生成）")
    private String qrcodeBase64;

}

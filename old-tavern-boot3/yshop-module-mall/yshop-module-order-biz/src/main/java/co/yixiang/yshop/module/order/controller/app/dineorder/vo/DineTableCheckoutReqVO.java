package co.yixiang.yshop.module.order.controller.app.dineorder.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DineTableCheckoutReqVO {
    @NotNull private Long tableId;
    @NotBlank @Size(max = 128) private String tableSessionToken;
    @Size(max = 64) private String requestId;
    @Size(max = 64) private String snapshot;
    @Size(max = 64) private String settlementNo;
    private String payType;
    private String platform;
    private String wxCode;
}

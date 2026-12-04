package co.yixiang.yshop.module.order.controller.app.dineorder.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.Map;

/** 同桌多笔堂食订单一次结账请求。 */
@Data
public class DineTableSettlementReqVO {

    @NotBlank
    private String requestId;

    /** 预览时读取的全部有效订单版本，避免漏结或并发结账。 */
    @NotEmpty
    private Map<Long, @NotNull Integer> expectedVersions;
}

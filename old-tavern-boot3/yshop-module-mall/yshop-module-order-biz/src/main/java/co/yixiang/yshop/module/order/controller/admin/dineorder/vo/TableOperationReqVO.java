package co.yixiang.yshop.module.order.controller.admin.dineorder.vo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class TableOperationReqVO {
    @NotBlank @Pattern(regexp = "CHANGE|MERGE|SPLIT") private String action;
    @NotNull @Positive private Long sourceTableId;
    @NotNull @Positive private Long targetTableId;
    @NotBlank @Size(max = 64) private String requestId;
    @NotBlank @Size(max = 200) private String reason;
    @NotNull private Map<Long, Integer> expectedVersions;
    private Long orderId;
    @Valid private List<Allocation> itemAllocations;

    @Data
    public static class Allocation {
        @NotNull @Positive private Long itemId;
        @NotNull @Min(1) private Integer quantity;
        /** 分出的数量中，现场确认实际属于目标桌的已上桌数量。 */
        @Min(0) private Integer servedQuantity;
    }
}

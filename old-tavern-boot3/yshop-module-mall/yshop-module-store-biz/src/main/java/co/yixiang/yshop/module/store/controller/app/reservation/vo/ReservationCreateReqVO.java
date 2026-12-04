package co.yixiang.yshop.module.store.controller.app.reservation.vo;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data public class ReservationCreateReqVO {
    @NotNull @Min(1) @Max(3) private Integer reservationType;
    @NotNull private Long shopId; private Long tableId;
    @NotNull @Future private LocalDateTime arriveTime; @Min(1) private Integer partySize;
    private String productItems; @Size(max = 32) private String contactMobile; @Size(max = 200) private String remark;
}

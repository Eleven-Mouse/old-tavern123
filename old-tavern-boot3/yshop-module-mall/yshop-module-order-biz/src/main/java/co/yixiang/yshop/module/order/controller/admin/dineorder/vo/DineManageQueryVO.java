package co.yixiang.yshop.module.order.controller.admin.dineorder.vo;

import co.yixiang.yshop.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
public class DineManageQueryVO extends PageParam {
    private String orderId;
    private String tableCode;
    private Long memberId;
    private Integer orderState;
    private Long oid;
    private String changeType;
    private Long operatorId;
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;
}

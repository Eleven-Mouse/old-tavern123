package co.yixiang.yshop.module.order.controller.admin.analysis.vo;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static co.yixiang.yshop.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

/** 经营分析公共筛选条件。 */
@Data
public class OrderAnalysisQueryReqVO {
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;
    private String categoryId;
    private Long productId;
    private Long tableId;
    private Long serverId;
}

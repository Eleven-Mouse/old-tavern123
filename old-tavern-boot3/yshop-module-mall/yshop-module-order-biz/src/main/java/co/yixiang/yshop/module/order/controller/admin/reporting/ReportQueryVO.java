package co.yixiang.yshop.module.order.controller.admin.reporting;

import jakarta.validation.constraints.*;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Data
public class ReportQueryVO {
    @Positive private Long shopId;
    @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) private LocalDate startDate;
    @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) private LocalDate endDate;
    @Positive private Long productId;
    @Pattern(regexp="\\d+") private String categoryId;
    @Positive private Long tableId;
    @Positive private Long serverId;
    @Pattern(regexp="range|week|month") private String period="range";
    @AssertTrue(message="营业日范围必须完整、顺序正确且不超过366天")
    public boolean isDateRangeValid(){
        return startDate==null&&endDate==null || startDate!=null&&endDate!=null&&!startDate.isAfter(endDate)&&ChronoUnit.DAYS.between(startDate,endDate)<366;
    }
}

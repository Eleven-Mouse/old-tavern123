package co.yixiang.yshop.module.order.dal.dataobject.workpayroll;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_work_shift")
public class WorkShiftDO extends BaseDO {
    @TableId private Long id;
    private Long shopId;
    private Long employeeId;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern="yyyy-MM-dd HH:mm:ss")
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using=com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer.class)
    private LocalDateTime startTime;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern="yyyy-MM-dd HH:mm:ss")
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using=com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer.class)
    private LocalDateTime endTime;
    private Long rateId;
    private BigDecimal hourlyRate;
    private Long startedBy;
    private Long finishedBy;
    private String startRequestId;
    private Long attendanceId;
    private Integer activeSlot;
    private Integer version;
}

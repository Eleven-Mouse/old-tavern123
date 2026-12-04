package co.yixiang.yshop.module.order.dal.dataobject.workpayroll;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("yshop_work_attendance_audit")
public class WorkAttendanceAuditDO extends BaseDO {
    @TableId private Long id;
    private Long shopId;
    private Long attendanceId;
    private Long operatorId;
    private String action;
    private String reason;
    private String beforeData;
    private String afterData;
}

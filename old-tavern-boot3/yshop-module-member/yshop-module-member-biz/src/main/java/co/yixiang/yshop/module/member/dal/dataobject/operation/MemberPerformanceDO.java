package co.yixiang.yshop.module.member.dal.dataobject.operation;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("yshop_member_performance")
public class MemberPerformanceDO {
    @TableId(type = IdType.AUTO) private Long id;
    private Long operationId;
    private Long sourceOperationId;
    private Long memberId;
    private Long shopId;
    private Long employeeId;
    private String employeeName;
    private BigDecimal amount;
    private LocalDate businessDate;
    private LocalDateTime createTime;
}

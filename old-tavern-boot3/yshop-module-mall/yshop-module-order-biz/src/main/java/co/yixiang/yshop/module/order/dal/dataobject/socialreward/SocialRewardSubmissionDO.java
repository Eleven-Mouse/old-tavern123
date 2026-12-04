package co.yixiang.yshop.module.order.dal.dataobject.socialreward;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

@com.alibaba.excel.annotation.ExcelIgnoreUnannotated
@Data
@EqualsAndHashCode(callSuper=true)
@TableName("yshop_social_reward_submission")
public class SocialRewardSubmissionDO extends BaseDO {
    @com.alibaba.excel.annotation.ExcelProperty("提交编号")
    @TableId private Long id;
    @com.alibaba.excel.annotation.ExcelProperty("门店ID")
    private Long shopId;
    @com.alibaba.excel.annotation.ExcelProperty("活动ID")
    private Long activityId;
    @com.alibaba.excel.annotation.ExcelProperty("员工ID")
    private Long employeeId;
    private Long evidenceId;
    private String contentHash;
    @com.alibaba.excel.annotation.ExcelProperty("提交时活动名称")
    private String activityTitle;
    @com.alibaba.excel.annotation.ExcelProperty("提交时活动要求")
    private String requirements;
    @com.alibaba.excel.annotation.ExcelProperty("提交时奖励金额（仅通过计奖）")
    private java.math.BigDecimal rewardAmount;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING,pattern="yyyy-MM-dd")
    @com.alibaba.excel.annotation.ExcelProperty("提交营业日")
    private java.time.LocalDate businessDate;
    @com.alibaba.excel.annotation.ExcelProperty("员工说明")
    private String note;
    @com.alibaba.excel.annotation.ExcelProperty("状态（0待审核/1通过/2驳回）")
    private Integer status;
    @com.alibaba.excel.annotation.ExcelProperty("审核人ID")
    private Long reviewerId;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern="yyyy-MM-dd HH:mm:ss")
    @com.fasterxml.jackson.databind.annotation.JsonSerialize(using=com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer.class)
    @com.alibaba.excel.annotation.ExcelProperty("审核时间")
    private java.time.LocalDateTime reviewTime;
    @com.alibaba.excel.annotation.ExcelProperty("审核说明")
    private String reviewReason;
}

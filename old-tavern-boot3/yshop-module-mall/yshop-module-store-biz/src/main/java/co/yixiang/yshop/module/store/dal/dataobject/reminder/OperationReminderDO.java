package co.yixiang.yshop.module.store.dal.dataobject.reminder;

import co.yixiang.yshop.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 门店运营提醒；状态：0未读、1已读、2已处理、3已关闭。 */
@TableName("yshop_operation_reminder")
@Data
@EqualsAndHashCode(callSuper = true)
public class OperationReminderDO extends BaseDO {
    @TableId private Long id;
    private Long shopId;
    private Long orderId;
    private String reminderKey;
    private String type;
    private String title;
    private String content;
    private Integer status;
    private LocalDateTime triggerTime;
    private Long handlerId;
    private String handleRemark;
    private LocalDateTime handleTime;
}

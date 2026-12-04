package co.yixiang.yshop.module.store.controller.admin.reminder;

import co.yixiang.yshop.framework.common.pojo.PageParam;
import lombok.Data;

@Data
public class OperationReminderPageReqVO extends PageParam {
    private Integer status;
    private String type;
}

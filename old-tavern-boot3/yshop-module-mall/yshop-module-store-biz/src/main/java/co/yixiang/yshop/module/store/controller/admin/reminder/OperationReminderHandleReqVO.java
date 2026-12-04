package co.yixiang.yshop.module.store.controller.admin.reminder;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class OperationReminderHandleReqVO {
    @NotBlank @Size(max = 200)
    private String remark;
}

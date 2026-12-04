package co.yixiang.yshop.module.store.controller.admin.backup;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.store.service.backup.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.quartz.SchedulerException;
import java.util.Map;
import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/store/database-backup")
@RequiredArgsConstructor
public class BackupStatusController {
    private final ManagedBackupService backups;
    private final BackupSchedule schedule;
    @GetMapping("/status")
    @PreAuthorize("@ss.hasPermission('system:backup:query')")
    public CommonResult<Map<String, Object>> status() throws SchedulerException {
        Map<String, Object> result = schedule.status();
        result.put("running", backups.running()); result.put("history", backups.history());
        return success(result);
    }
}

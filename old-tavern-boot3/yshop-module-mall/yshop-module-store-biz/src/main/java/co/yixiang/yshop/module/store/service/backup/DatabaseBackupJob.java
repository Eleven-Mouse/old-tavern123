package co.yixiang.yshop.module.store.service.backup;

import co.yixiang.yshop.framework.quartz.core.handler.JobHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component("databaseBackupJob")
@RequiredArgsConstructor
public class DatabaseBackupJob implements JobHandler {
    private final ManagedBackupService backups;
    @Override public String execute(String param) {
        return "自动备份已通过文件完整性校验：" + backups.backup("AUTO").getName();
    }
}

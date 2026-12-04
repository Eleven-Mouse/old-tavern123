package co.yixiang.yshop.module.store.service.backup;

import co.yixiang.yshop.framework.quartz.core.enums.JobDataKeyEnum;
import co.yixiang.yshop.framework.quartz.core.handler.JobHandlerInvoker;
import lombok.RequiredArgsConstructor;
import org.quartz.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import java.util.*;

/** 使用已有Quartz和JobHandler，不创建第二套调度器；启用配置后幂等注册。 */
@Component
@RequiredArgsConstructor
public class BackupSchedule {
    private final ObjectProvider<Scheduler> schedulers;
    private final ManagedBackupService backups;
    @Value("${yshop.backup.auto-enabled:false}") private boolean enabled;
    @Value("${yshop.backup.cron:0 0 4 * * ?}") private String cron;
    @Value("${yshop.backup.retention-days:30}") private int retentionDays;
    private static final String KEY = "databaseBackupJob";

    @EventListener(ApplicationReadyEvent.class)
    public void initialize() throws SchedulerException {
        if (!backups.running()) backups.recoverInterrupted();
        Scheduler scheduler = schedulers.getIfAvailable();
        if (scheduler == null) {
            if (enabled) throw new IllegalStateException("自动备份已启用但Quartz不可用");
            return;
        }
        JobKey key = new JobKey(KEY);
        if (!enabled) { if (scheduler.checkExists(key)) scheduler.pauseJob(key); return; }
        if (retentionDays < 1) throw new IllegalStateException("备份保留天数必须大于0");
        JobDetail job = JobBuilder.newJob(JobHandlerInvoker.class).withIdentity(key)
                .usingJobData(JobDataKeyEnum.JOB_ID.name(), 0L)
                .usingJobData(JobDataKeyEnum.JOB_HANDLER_NAME.name(), KEY).build();
        Trigger trigger = TriggerBuilder.newTrigger().withIdentity(KEY).forJob(key)
                .withSchedule(CronScheduleBuilder.cronSchedule(cron).inTimeZone(TimeZone.getTimeZone("Asia/Shanghai"))
                        .withMisfireHandlingInstructionDoNothing())
                .usingJobData(JobDataKeyEnum.JOB_HANDLER_PARAM.name(), "")
                .usingJobData(JobDataKeyEnum.JOB_RETRY_COUNT.name(), 0)
                .usingJobData(JobDataKeyEnum.JOB_RETRY_INTERVAL.name(), 0).build();
        try {
            if (scheduler.checkExists(key)) scheduler.rescheduleJob(new TriggerKey(KEY), trigger);
            else scheduler.scheduleJob(job, trigger);
        } catch (ObjectAlreadyExistsException concurrentStartup) {
            scheduler.rescheduleJob(new TriggerKey(KEY), trigger);
        }
        scheduler.resumeJob(key);
    }

    public Map<String, Object> status() throws SchedulerException {
        Scheduler scheduler = schedulers.getIfAvailable();
        Trigger trigger = scheduler == null ? null : scheduler.getTrigger(new TriggerKey(KEY));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("enabled", enabled); result.put("cron", cron); result.put("timezone", "Asia/Shanghai");
        result.put("retentionDays", retentionDays); result.put("nextRun", enabled && trigger != null ? trigger.getNextFireTime() : null);
        result.put("offsiteCopyConfigured", false);
        return result;
    }
}

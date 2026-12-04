package co.yixiang.yshop.module.store.service.backup;

import org.junit.jupiter.api.*;
import org.quartz.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BackupScheduleTest {
    @Test void configurationRegistersInExistingQuartzWithBeijingTimezoneAndNoImmediateMisfire() throws Exception {
        var scheduler = mock(Scheduler.class);
        var backups = mock(ManagedBackupService.class);
        @SuppressWarnings("unchecked") ObjectProvider<Scheduler> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(scheduler);
        var service = new BackupSchedule(provider, backups);
        ReflectionTestUtils.setField(service, "enabled", true); ReflectionTestUtils.setField(service, "cron", "0 0 4 * * ?");
        ReflectionTestUtils.setField(service, "retentionDays", 30);
        service.initialize();
        var trigger = org.mockito.ArgumentCaptor.forClass(Trigger.class);
        verify(scheduler).scheduleJob(any(JobDetail.class), trigger.capture());
        var cron = (CronTrigger) trigger.getValue();
        assertEquals("Asia/Shanghai", cron.getTimeZone().getID()); assertEquals("0 0 4 * * ?", cron.getCronExpression());
        assertEquals(CronTrigger.MISFIRE_INSTRUCTION_DO_NOTHING, cron.getMisfireInstruction());
        when(scheduler.checkExists(new JobKey("databaseBackupJob"))).thenReturn(true);
        service.initialize(); verify(scheduler).rescheduleJob(eq(new TriggerKey("databaseBackupJob")), any());
    }
    @Test void disabledConfigurationPausesExistingJobButDoesNotExecuteDatabaseCommands() throws Exception {
        var scheduler = mock(Scheduler.class); var backups = mock(ManagedBackupService.class);
        @SuppressWarnings("unchecked") ObjectProvider<Scheduler> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(scheduler);
        when(scheduler.checkExists(new JobKey("databaseBackupJob"))).thenReturn(true);
        var service = new BackupSchedule(provider, backups); service.initialize();
        verify(scheduler).pauseJob(new JobKey("databaseBackupJob")); verify(backups, never()).backup(anyString());
    }
    @Test void enabledWithoutSchedulerFailsExplicitly() {
        @SuppressWarnings("unchecked") ObjectProvider<Scheduler> provider = mock(ObjectProvider.class);
        var service = new BackupSchedule(provider, mock(ManagedBackupService.class)); ReflectionTestUtils.setField(service, "enabled", true);
        assertThrows(IllegalStateException.class, service::initialize);
    }
}

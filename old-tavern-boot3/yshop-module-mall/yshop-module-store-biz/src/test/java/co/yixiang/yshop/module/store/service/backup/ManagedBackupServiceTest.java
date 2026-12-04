package co.yixiang.yshop.module.store.service.backup;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.store.api.reminder.OperationReminderApi;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;
import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ManagedBackupServiceTest {
    @TempDir Path dir;
    ManagedBackupService service;
    OperationReminderApi reminders;
    private static final String SQL = "-- MySQL dump\nCREATE TABLE example (id BIGINT PRIMARY KEY);\nINSERT INTO example VALUES (1);\n-- Dump completed on isolated-test\n";
    @BeforeEach void setup() throws Exception {
        service = spy(new ManagedBackupService()); reminders = mock(OperationReminderApi.class);
        set("directory", dir.toString()); set("retentionDays", 30); set("timeoutSeconds", 1);
        set("host", "isolated-test"); set("port", 3306); set("database", "isolated_test");
        set("username", "test"); set("password", "secret-never-log"); set("dumpCommand", "unused"); set("mysqlCommand", "unused");
        set("reminders", reminders); set("shopId", 1L); set("environment", new MockEnvironment());
        doAnswer(call -> { Files.writeString(call.getArgument(1), SQL); return null; }).when(service).execute(eq(true), any());
    }
    void set(String key, Object value) { ReflectionTestUtils.setField(service, key, value); }
    @Test void successPublishesOnlyValidatedFileAndPersistsMetadata() {
        var run = service.backup("MANUAL");
        assertEquals("SUCCESS", run.getStatus()); assertEquals(64, run.getSha256().length());
        assertTrue(run.isVerified()); assertTrue(run.getFinishedAt() >= run.getStartedAt());
        assertEquals(1, service.files().size()); assertTrue(service.files().get(0).isVerified());
        assertFalse(Files.exists(dir.resolve(run.getName() + ".part")));
        assertEquals("MANUAL", service.history().get(0).getSource());
    }
    @Test void commandFailureKeepsLastGoodBackupAndRecordsAlert() throws Exception {
        var good = service.backup("AUTO");
        doAnswer(call -> { Files.writeString(call.getArgument(1), "partial"); throw new ServiceException(500, "private-password"); })
                .when(service).execute(eq(true), any());
        assertThrows(ServiceException.class, () -> service.backup("AUTO"));
        assertTrue(Files.exists(dir.resolve(good.getName()))); assertEquals(1, service.files().size());
        assertTrue(service.history().stream().anyMatch(r -> r.getStatus().equals("FAILED")));
        assertTrue(service.history().stream().noneMatch(r -> r.getError().contains("private-password")));
        verify(reminders).createOrReopen(eq(1L), anyLong(), eq("DATABASE_BACKUP_FAILED"), anyString(), anyString());
        try (var files = Files.list(dir)) { assertTrue(files.noneMatch(p -> p.toString().endsWith(".part"))); }
    }
    @Test void emptyDumpIsNotRecoverable() throws Exception {
        doAnswer(call -> { Files.writeString(call.getArgument(1), ""); return null; }).when(service).execute(eq(true), any());
        assertThrows(ServiceException.class, () -> service.backup("AUTO")); assertTrue(service.files().isEmpty());
    }
    @Test void truncatedDumpWithSuccessfulCommandIsNotPublished() throws Exception {
        doAnswer(call -> { Files.writeString(call.getArgument(1), SQL.replace("-- Dump completed on isolated-test", "-- truncated")); return null; }).when(service).execute(eq(true), any());
        assertThrows(ServiceException.class, () -> service.backup("AUTO")); assertTrue(service.files().isEmpty());
    }
    @Test void sharedLockRejectsManualAndAutomaticOperations() throws Exception {
        try (FileChannel ch = FileChannel.open(dir.resolve(".backup.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock lock = ch.lock()) {
            assertTrue(service.running());
            assertThrows(ServiceException.class, () -> service.backup("MANUAL"));
            assertThrows(ServiceException.class, () -> service.backup("AUTO"));
            verify(service, never()).execute(anyBoolean(), any());
        }
        assertFalse(service.running());
    }
    @Test void cleanupOnlyDeletesOldManagedBackupsKeepsLatestAndSafetyCopies() throws Exception {
        var oldest = service.backup("AUTO"); var newest = service.backup("MANUAL"); var safety = service.backup("BEFORE_RESTORE");
        age(oldest.getName(), 10); age(newest.getName(), 20); age(safety.getName(), 30);
        Path unrelated = dir.resolve("arbitrary-old.sql"); Files.writeString(unrelated, SQL);
        service.cleanup();
        assertFalse(Files.exists(dir.resolve(oldest.getName())));
        assertTrue(Files.exists(dir.resolve(newest.getName()))); assertTrue(Files.exists(dir.resolve(safety.getName())));
        assertTrue(Files.exists(unrelated));
        assertTrue(service.history().stream().filter(r -> r.getName().equals(oldest.getName())).findFirst().orElseThrow().isDeleted());
    }
    @Test void lastSuccessSurvivesEvenWhenOlderThanRetention() throws Exception {
        var run = service.backup("AUTO"); age(run.getName(), 10); service.cleanup();
        assertTrue(Files.exists(dir.resolve(run.getName())));
    }
    @Test void tamperedManifestCannotDeleteOutsideManagedDirectory() throws Exception {
        var first = service.backup("AUTO"); service.backup("AUTO");
        Path outside = dir.resolveSibling("outside-" + UUID.randomUUID() + ".sql");
        try {
            Files.writeString(outside, SQL);
            age(first.getName(), 1); update(first.getName(), "name", "../" + outside.getFileName());
            service.cleanup(); assertTrue(Files.exists(outside)); assertTrue(Files.exists(dir.resolve(first.getName())));
        } finally { Files.deleteIfExists(outside); }
    }
    @Test void modifiedOrUnmanagedFileCannotBeRestored() throws Exception {
        allowRestore();
        var run = service.backup("MANUAL"); Files.writeString(dir.resolve(run.getName()), SQL.replace("example", "changed"));
        assertFalse(service.files().get(0).isVerified());
        assertThrows(ServiceException.class, () -> service.restore(run.getName()));
        Files.writeString(dir.resolve("unmanaged.sql"), SQL);
        assertThrows(ServiceException.class, () -> service.restore("unmanaged.sql"));
        assertThrows(ServiceException.class, () -> service.restore("../outside.sql"));
        verify(service, never()).execute(eq(false), any());
    }
    @Test void restoreRequiresExplicitMaintenanceEnvironmentAndCreatesSafetyCopy() throws Exception {
        var run = service.backup("MANUAL");
        assertThrows(ServiceException.class, () -> service.restore(run.getName()));
        set("restoreEnabled", true); assertThrows(ServiceException.class, () -> service.restore(run.getName()));
        allowRestore(); doNothing().when(service).execute(eq(false), any()); service.restore(run.getName());
        assertTrue(service.history().stream().anyMatch(r -> r.getSource().equals("BEFORE_RESTORE") && r.isVerified()));
        assertTrue(service.history().stream().anyMatch(r -> r.getSource().equals("RESTORE") && r.getStatus().equals("SUCCESS")));
    }
    @Test void timeoutDestroysProcessWithoutInheritingSensitiveStderr() throws Exception {
        doCallRealMethod().when(service).execute(anyBoolean(), any());
        Process process = mock(Process.class);
        when(process.waitFor(1, TimeUnit.SECONDS)).thenReturn(false); when(process.isAlive()).thenReturn(true);
        when(process.descendants()).thenReturn(java.util.stream.Stream.empty());
        doAnswer(call -> {
            ProcessBuilder builder = call.getArgument(0);
            assertEquals(ProcessBuilder.Redirect.DISCARD, builder.redirectError());
            assertFalse(builder.command().toString().contains("secret-never-log"));
            assertEquals("secret-never-log", builder.environment().get("MYSQL_PWD")); return process;
        }).when(service).startProcess(any());
        assertThrows(ServiceException.class, () -> service.backup("AUTO")); verify(process).destroyForcibly();
        assertTrue(service.files().isEmpty());
    }
    @Test void interruptedManifestNeverBecomesRecoverable() throws Exception {
        var run = service.backup("AUTO"); update(run.getName(), "status", "RUNNING");
        service.recoverInterrupted();
        assertEquals("INTERRUPTED", service.history().get(0).getStatus()); assertTrue(service.files().isEmpty());
        verify(reminders).createOrReopen(anyLong(), anyLong(), anyString(), anyString(), anyString());
    }
    private void allowRestore() { MockEnvironment env = new MockEnvironment(); env.setActiveProfiles("restore-maintenance"); set("environment", env); set("restoreEnabled", true); }
    private void age(String name, long millis) throws IOException { update(name, "startedAt", "" + millis); update(name, "finishedAt", "" + millis); }
    private void update(String name, String key, String value) throws IOException {
        Path manifest = dir.resolve(name.replace(".sql", ".properties")); Properties p = new Properties();
        try (InputStream in = Files.newInputStream(manifest)) { p.load(in); } p.setProperty(key, value);
        try (OutputStream out = Files.newOutputStream(manifest)) { p.store(out, "test"); }
    }
}

package co.yixiang.yshop.module.store.service.backup;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.store.api.reminder.OperationReminderApi;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.security.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** 正式文件必须有成功清单；备份、恢复及清理共用操作系统文件锁。 */
@Service
public class ManagedBackupService {
    @Value("${yshop.backup.directory:./data/backup}") private String directory;
    @Value("${yshop.backup.mysql.host:127.0.0.1}") private String host;
    @Value("${yshop.backup.mysql.port:3306}") private int port;
    @Value("${yshop.backup.mysql.database:}") private String database;
    @Value("${yshop.backup.mysql.username:}") private String username;
    @Value("${yshop.backup.mysql.password:}") private String password;
    @Value("${yshop.backup.mysql.dump-command:mysqldump}") private String dumpCommand;
    @Value("${yshop.backup.mysql.command:mysql}") private String mysqlCommand;
    @Value("${yshop.backup.timeout-seconds:600}") private int timeoutSeconds;
    @Value("${yshop.backup.retention-days:30}") private int retentionDays;
    @Value("${yshop.backup.restore-enabled:false}") private boolean restoreEnabled;
    @Value("${yshop.backup.shop-id:0}") private Long shopId;
    @Resource private OperationReminderApi reminders;
    @Resource private Environment environment;
    private static final String PREFIX = "old-tavern-";
    private static final java.util.regex.Pattern NAME = java.util.regex.Pattern.compile("old-tavern-[0-9a-f-]{36}\\.sql");

    public List<Run> history() {
        try (var files = Files.list(root())) {
            return files.filter(p -> p.getFileName().toString().matches("old-tavern-[0-9a-f-]{36}\\.properties"))
                    .filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                    .map(this::read).sorted(Comparator.comparingLong(Run::getStartedAt).reversed()).toList();
        } catch (IOException e) { throw failure("读取备份记录失败"); }
    }

    public List<Run> files() {
        return history().stream().filter(r -> "SUCCESS".equals(r.status) && !r.deleted)
                .peek(r -> { if (!present(r)) r.verified = false; }).toList();
    }

    public Run backup(String source) {
        return exclusive(() -> {
            Run run = dump(source);
            // 仅新备份成功后清理，失败时绝不触碰历史成功副本。
            try { cleanup(); }
            catch (RuntimeException ex) {
                Run cleanup = newRun("CLEANUP"); cleanup.status = "FAILED";
                cleanup.finishedAt = System.currentTimeMillis(); cleanup.error = "备份成功但保留清理失败，请管理员核对目录；禁止手工批量删除SQL";
                save(cleanup); alert(cleanup); throw ex;
            }
            return run;
        });
    }

    public void restore(String name) {
        if (!restoreEnabled || Arrays.stream(environment.getActiveProfiles()).noneMatch(p -> p.equals("restore-maintenance")))
            throw failure("恢复已禁用；必须停业并使用隔离维护配置，经备份与风险确认后执行");
        exclusive(() -> {
            Run original = files().stream().filter(r -> r.name.equals(name)).findFirst()
                    .orElseThrow(() -> failure("文件没有成功备份记录"));
            if (!valid(original)) throw failure("备份大小或SHA-256校验失败，禁止恢复");
            dump("BEFORE_RESTORE");
            Run audit = newRun("RESTORE");
            audit.status = "RUNNING"; audit.targetName = name; save(audit);
            try {
                execute(false, safe(name));
                audit.status = "SUCCESS";
            } catch (RuntimeException ex) {
                audit.status = "FAILED"; audit.error = "恢复失败，数据库可能已部分覆盖；停止营业并联系管理员";
                alert(audit); throw ex;
            } finally { audit.finishedAt = System.currentTimeMillis(); save(audit); }
            return null;
        });
    }

    private Run dump(String source) {
        Run run = newRun(source);
        Path temp = safe(run.name + ".part");
        save(run);
        try {
            execute(true, temp);
            run.size = Files.size(temp);
            if (run.size < 64) throw failure("备份文件为空或过小");
            validateDump(temp, run.size);
            // 标记只代表文件完整性，不能替代隔离库恢复演练。
            run.sha256 = digest(temp);
            Files.move(temp, safe(run.name), StandardCopyOption.ATOMIC_MOVE);
            run.fileModifiedAt = Files.getLastModifiedTime(safe(run.name), LinkOption.NOFOLLOW_LINKS).toMillis();
            run.status = "SUCCESS"; run.verified = true;
        } catch (Exception e) {
            run.status = "FAILED"; run.error = "数据库备份失败，请检查命令、超时、磁盘与受控配置";
            alert(run);
            throw failure(run.error);
        } finally {
            run.finishedAt = System.currentTimeMillis();
            save(run);
            try { Files.deleteIfExists(temp); } catch (IOException ignored) { /* 临时文件不进入恢复列表。 */ }
        }
        return run;
    }

    void cleanup() {
        if (retentionDays < 1) throw failure("备份保留天数必须大于0");
        List<Run> successes = files().stream().filter(r -> r.verified && !"BEFORE_RESTORE".equals(r.source)
                && !"RESTORE".equals(r.source)).toList();
        if (successes.size() < 2) return;
        if (!valid(successes.get(0))) throw failure("最近成功备份校验异常，停止保留清理");
        long cutoff = Instant.now().minus(Duration.ofDays(retentionDays)).toEpochMilli();
        for (Run r : successes.subList(1, successes.size())) {
            if (r.finishedAt >= cutoff) continue;
            try {
                Files.delete(safe(r.name)); r.deleted = true; save(r);
            } catch (IOException e) { throw failure("保留清理失败，已保留其他备份和执行记录"); }
        }
    }

    void execute(boolean dump, Path file) {
        if (database == null || database.isBlank() || username == null || username.isBlank()
                || password == null || password.isBlank() || timeoutSeconds < 1) throw failure("数据库命令配置不完整");
        List<String> args = new ArrayList<>(List.of(dump ? dumpCommand : mysqlCommand,
                "--host=" + host, "--port=" + port, "--user=" + username));
        if (dump) args.addAll(List.of("--single-transaction", "--routines", "--events", "--triggers"));
        args.add(database);
        Process process = null;
        try {
            ProcessBuilder builder = new ProcessBuilder(args);
            builder.environment().put("MYSQL_PWD", password);
            // 不把原始stderr传到普通日志，避免命令或服务端错误泄露敏感信息。
            builder.redirectError(ProcessBuilder.Redirect.DISCARD);
            if (dump) builder.redirectOutput(file.toFile());
            else { builder.redirectInput(file.toFile()); builder.redirectOutput(ProcessBuilder.Redirect.DISCARD); }
            process = startProcess(builder);
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) throw failure("数据库命令超时");
            if (process.exitValue() != 0) throw failure("数据库命令失败");
        } catch (IOException e) { throw failure("无法启动数据库客户端");
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw failure("数据库命令被中断");
        } finally {
            if (process != null && process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly); process.destroyForcibly();
                try { process.waitFor(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
        }
    }

    Process startProcess(ProcessBuilder builder) throws IOException { return builder.start(); }

    public void recoverInterrupted() {
        exclusive(() -> {
            for (Run run : history()) {
                if (!"RUNNING".equals(run.status)) continue;
                run.status = "INTERRUPTED"; run.finishedAt = System.currentTimeMillis();
                run.error = "上次执行中断，文件未经完整校验；请检查磁盘和任务日志";
                save(run); alert(run);
            }
            return null;
        });
    }

    private <T> T exclusive(java.util.function.Supplier<T> action) {
        try (FileChannel channel = FileChannel.open(safe(".backup.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            FileLock lock;
            try { lock = channel.tryLock(); } catch (OverlappingFileLockException e) { lock = null; }
            if (lock == null) throw failure("备份或恢复正在执行，请稍后再试");
            try (FileLock held = lock) { return action.get(); }
        } catch (IOException e) { throw failure("无法获取备份目录互斥锁"); }
    }

    public boolean running() {
        try (FileChannel channel = FileChannel.open(safe(".backup.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            try {
                FileLock lock = channel.tryLock();
                if (lock == null) return true;
                lock.release(); return false;
            } catch (OverlappingFileLockException e) { return true; }
        } catch (IOException e) { throw failure("无法读取备份互斥状态"); }
    }

    private Run newRun(String source) {
        Run r = new Run(); r.name = PREFIX + UUID.randomUUID() + ".sql";
        r.source = source; r.status = "RUNNING"; r.startedAt = System.currentTimeMillis(); return r;
    }
    private Path root() {
        try { return Files.createDirectories(Path.of(directory).toAbsolutePath().normalize()).toRealPath(); }
        catch (IOException e) { throw failure("备份目录不可用"); }
    }
    private Path safe(String name) {
        Path dir = root(), path = dir.resolve(name).normalize();
        if (!path.getParent().equals(dir) || Files.isSymbolicLink(path)) throw failure("备份路径越界或符号链接");
        return path;
    }
    private boolean valid(Run r) {
        if (!NAME.matcher(r.name).matches()) return false;
        try { Path file = safe(r.name); return Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                && Files.size(file) == r.size && Objects.equals(digest(file), r.sha256); }
        catch (Exception e) { return false; }
    }
    private boolean present(Run r) {
        if (!NAME.matcher(r.name).matches()) return false;
        try {
            Path file = safe(r.name);
            return Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) && Files.size(file) == r.size
                    && Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS).toMillis() == r.fileModifiedAt;
        } catch (Exception e) { return false; }
    }
    private String digest(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[65536]; int size;
            while ((size = in.read(buffer)) != -1) sha.update(buffer, 0, size);
            return HexFormat.of().formatHex(sha.digest());
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private void validateDump(Path file, long size) throws IOException {
        try (var channel = FileChannel.open(file, StandardOpenOption.READ)) {
            var head = java.nio.ByteBuffer.allocate((int) Math.min(256, size)); channel.read(head);
            String header = new String(head.array(), java.nio.charset.StandardCharsets.UTF_8);
            var tail = java.nio.ByteBuffer.allocate((int) Math.min(8192, size)); channel.position(Math.max(0, size - tail.capacity())); channel.read(tail);
            String footer = new String(tail.array(), java.nio.charset.StandardCharsets.UTF_8);
            if (!(header.contains("-- MySQL dump") || header.contains("-- MariaDB dump")) || !footer.contains("-- Dump completed on "))
                throw failure("备份缺少标准dump头或完成标记，不能发布为可恢复文件");
        }
    }
    private void save(Run r) {
        Properties p = new Properties();
        p.setProperty("name", r.name); p.setProperty("source", r.source); p.setProperty("status", r.status);
        p.setProperty("startedAt", "" + r.startedAt); p.setProperty("finishedAt", "" + r.finishedAt);
        p.setProperty("size", "" + r.size); p.setProperty("sha256", r.sha256); p.setProperty("error", r.error);
        p.setProperty("deleted", "" + r.deleted); p.setProperty("targetName", r.targetName);
        p.setProperty("fileModifiedAt", "" + r.fileModifiedAt);
        Path target = safe(r.name.replace(".sql", ".properties")), tmp = safe(target.getFileName() + ".part");
        try { try (OutputStream out = Files.newOutputStream(tmp)) { p.store(out, "old-tavern backup manifest"); }
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { throw failure("无法持久化备份记录；禁止据此文件恢复"); }
    }
    private Run read(Path path) {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(path)) {
            p.load(in); Run r = new Run(); r.name = p.getProperty("name"); r.source = p.getProperty("source");
            r.status = p.getProperty("status"); r.startedAt = Long.parseLong(p.getProperty("startedAt"));
            r.finishedAt = Long.parseLong(p.getProperty("finishedAt")); r.size = Long.parseLong(p.getProperty("size"));
            r.sha256 = p.getProperty("sha256"); r.error = p.getProperty("error"); r.deleted = Boolean.parseBoolean(p.getProperty("deleted"));
            r.fileModifiedAt = Long.parseLong(p.getProperty("fileModifiedAt", "0"));
            r.targetName = p.getProperty("targetName", ""); r.verified = "SUCCESS".equals(r.status) && !r.deleted; return r;
        } catch (IOException | RuntimeException e) { throw failure("备份清单损坏，请管理员检查"); }
    }
    private void alert(Run r) {
        try { reminders.createOrReopen(shopId, -r.startedAt, "DATABASE_BACKUP_FAILED", "数据库备份或恢复失败", r.error); }
        catch (RuntimeException ignored) { /* 清单仍记录失败；Quartz日志同步保留任务失败。 */ }
    }
    private ServiceException failure(String message) { return new ServiceException(409, message); }

    @Data public static class Run {
        private String name, source, status;
        private String sha256 = "", error = "", targetName = "";
        private long startedAt, finishedAt, size, fileModifiedAt;
        private boolean verified, deleted;
    }
}

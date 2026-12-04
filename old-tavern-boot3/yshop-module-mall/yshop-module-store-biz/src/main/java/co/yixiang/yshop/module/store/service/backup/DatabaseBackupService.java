package co.yixiang.yshop.module.store.service.backup;

import lombok.Getter;
import lombok.Setter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DatabaseBackupService {
    private final ManagedBackupService managed;

    public List<BackupFile> list() {
        return managed.files().stream().filter(ManagedBackupService.Run::isVerified)
                .filter(r -> !"RESTORE".equals(r.getSource())).map(this::project).toList();
    }
    public BackupFile backup() { return project(managed.backup("MANUAL")); }
    public void restore(String fileName) { managed.restore(fileName); }

    private BackupFile project(ManagedBackupService.Run r) {
        BackupFile f = new BackupFile();
        f.setName(r.getName()); f.setSize(r.getSize()); f.setCreateTime(r.getFinishedAt());
        f.setSource(r.getSource()); f.setVerified(r.isVerified()); f.setSha256(r.getSha256());
        return f;
    }
    @Getter @Setter public static class BackupFile {
        private String name;
        private Long size;
        private Long createTime;
        private String source;
        private boolean verified;
        private String sha256;
    }
}

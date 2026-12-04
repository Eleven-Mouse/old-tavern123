package co.yixiang.yshop.module.store.controller.admin.backup;

import co.yixiang.yshop.framework.common.pojo.CommonResult;
import co.yixiang.yshop.module.store.service.backup.DatabaseBackupService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static co.yixiang.yshop.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/store/database-backup")
@RequiredArgsConstructor
@Validated
public class DatabaseBackupController {
    private final DatabaseBackupService service;

    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermission('system:backup:query')")
    public CommonResult<List<DatabaseBackupService.BackupFile>> list() { return success(service.list()); }

    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('system:backup:create')")
    public CommonResult<DatabaseBackupService.BackupFile> create() { return success(service.backup()); }

    @PostMapping("/restore")
    @PreAuthorize("@ss.hasPermission('system:backup:restore')")
    public CommonResult<Boolean> restore(@Valid @RequestBody RestoreReqVO req) {
        if (!"恢复".equals(req.getConfirmation())) return success(false);
        service.restore(req.getFileName());
        return success(true);
    }

    @Data
    public static class RestoreReqVO {
        @NotBlank private String fileName;
        @NotBlank private String confirmation;
    }
}

package co.yixiang.yshop.module.store.service.table;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 桌台状态缓存启动重建：服务启动时以 MySQL 为事实源整体重建 table:status:{shopId}
 * 用于离线容错（Redis 故障恢复后自动补齐）
 *
 * @author yshop
 */
@Slf4j
@Component
public class TableStatusInitRunner implements ApplicationRunner {

    @Resource
    private TableService tableService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            // Redis 不可用时 DAO 内部已降级为日志，不阻断启动
            tableService.rebuildAllStatusCache();
            log.info("[run][桌台状态缓存启动重建完成]");
        } catch (Exception ex) {
            log.warn("[run][桌台状态缓存启动重建失败]", ex);
        }
    }

}

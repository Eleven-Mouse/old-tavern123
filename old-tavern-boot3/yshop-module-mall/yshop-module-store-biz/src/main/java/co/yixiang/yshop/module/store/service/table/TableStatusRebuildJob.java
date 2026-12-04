package co.yixiang.yshop.module.store.service.table;

import co.yixiang.yshop.framework.quartz.core.handler.JobHandler;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 桌台状态缓存周期对账 Job：以 MySQL 为事实源幂等重建 table:status:{shopId}
 * 治愈运行期漂移（Redis 闪断/广播丢失导致的状态不一致）
 *
 * 在 基础设施 -> 定时任务 注册：handlerName = tableStatusRebuildJob，建议 5 分钟一次
 *
 * @author yshop
 */
@Slf4j
@Component("tableStatusRebuildJob")
public class TableStatusRebuildJob implements JobHandler {

    @Resource
    private TableService tableService;

    @Override
    public String execute(String param) {
        tableService.rebuildAllStatusCache();
        return "桌台状态缓存重建完成";
    }

}

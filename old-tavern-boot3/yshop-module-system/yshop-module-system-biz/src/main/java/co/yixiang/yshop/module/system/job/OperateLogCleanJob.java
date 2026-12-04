package co.yixiang.yshop.module.system.job;

import co.yixiang.yshop.framework.quartz.core.handler.JobHandler;
import co.yixiang.yshop.module.system.service.logger.OperateLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;

/**
 * 物理删除 N 天前的后台操作日志的 Job
 *
 * 留存策略：全部日志统一保留 365 天（2026-11-08 老板已确认）。
 *
 * @author yshop
 */
@Component
@Slf4j
public class OperateLogCleanJob implements JobHandler {

    @Resource
    private OperateLogService operateLogService;

    /**
     * 清理超过（365）天的日志
     */
    private static final Integer JOB_CLEAN_RETAIN_DAY = 365;

    /**
     * 每次删除间隔的条数，如果值太高可能会造成数据库的压力过大
     */
    private static final Integer DELETE_LIMIT = 100;

    @Override
    public String execute(String param) {
        Integer count = operateLogService.cleanOperateLog(JOB_CLEAN_RETAIN_DAY, DELETE_LIMIT);
        log.info("[execute][定时执行清理操作日志数量 ({}) 个]", count);
        return String.format("定时执行清理操作日志数量 %s 个", count);
    }

}

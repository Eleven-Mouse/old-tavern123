package co.yixiang.yshop.module.system.service.logger;

import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.common.util.object.BeanUtils;
import co.yixiang.yshop.module.system.api.logger.dto.OperateLogCreateReqDTO;
import co.yixiang.yshop.module.system.api.logger.dto.OperateLogPageReqDTO;
import co.yixiang.yshop.module.system.controller.admin.logger.vo.operatelog.OperateLogPageReqVO;
import co.yixiang.yshop.module.system.dal.dataobject.logger.OperateLogDO;
import co.yixiang.yshop.module.system.dal.mysql.logger.OperateLogMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

/**
 * 操作日志 Service 实现类
 *
 * @author yshop
 */
@Service
@Validated
@Slf4j
public class OperateLogServiceImpl implements OperateLogService {

    @Resource
    private OperateLogMapper operateLogMapper;

    @Override
    public void createOperateLog(OperateLogCreateReqDTO createReqDTO) {
        OperateLogDO log = BeanUtils.toBean(createReqDTO, OperateLogDO.class);
        operateLogMapper.insert(log);
    }

    @Override
    public PageResult<OperateLogDO> getOperateLogPage(OperateLogPageReqVO pageReqVO) {
        var page = operateLogMapper.selectPage(pageReqVO);
        page.getList().forEach(log -> log.setAction(redact(log)));
        return page;
    }

    @Override
    public PageResult<OperateLogDO> getOperateLogPage(OperateLogPageReqDTO pageReqDTO) {
        var page = operateLogMapper.selectPage(pageReqDTO);
        page.getList().forEach(log -> log.setAction(redact(log)));
        return page;
    }

    private String redact(OperateLogDO log) {
        String action = log.getAction();
        if (action == null) return null;
        action = action.replaceFirst("(?s)的密码从【.*", "的密码已重置（敏感内容已隐藏）");
        if (co.yixiang.yshop.module.system.enums.LogRecordConstants.SYSTEM_USER_TYPE.equals(log.getType())) {
            action = action.replaceAll("(?<!\\d)(1[3-9]\\d)\\d{4}(\\d{4})(?!\\d)", "$1****$2")
                    .replaceAll("[A-Za-z0-9._%+-]+@([A-Za-z0-9.-]+)", "***@$1");
        }
        return action;
    }

    @Override
    public Integer cleanOperateLog(Integer exceedDay, Integer deleteLimit) {
        int count = 0;
        java.time.LocalDateTime expireDate = java.time.LocalDateTime.now().minusDays(exceedDay);
        // 循环删除，直到没有满足条件的数据
        for (int i = 0; i < Short.MAX_VALUE; i++) {
            int deleteCount = operateLogMapper.deleteByCreateTimeLt(expireDate, deleteLimit);
            count += deleteCount;
            // 达到删除预期条数，说明到底了
            if (deleteCount < deleteLimit) {
                break;
            }
        }
        return count;
    }
}

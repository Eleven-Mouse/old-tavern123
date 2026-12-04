package co.yixiang.yshop.module.voucher.service;

import co.yixiang.yshop.framework.quartz.core.handler.JobHandler;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/** 在任务中心配置为每小时运行；只把未用完且已过期的券标记为过期。 */
@Component("voucherExpireJob")
public class VoucherExpireJob implements JobHandler {
    @Resource private VoucherService voucherService;
    @Override public String execute(String param) { return "标记过期验券 " + voucherService.expireVouchers() + " 条"; }
}

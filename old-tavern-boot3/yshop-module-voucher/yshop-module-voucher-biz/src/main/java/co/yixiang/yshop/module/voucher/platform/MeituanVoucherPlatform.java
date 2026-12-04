package co.yixiang.yshop.module.voucher.platform;
import org.springframework.stereotype.Component;
@Component public class MeituanVoucherPlatform extends AbstractPendingVoucherPlatform { @Override public String platform() { return "meituan"; } }

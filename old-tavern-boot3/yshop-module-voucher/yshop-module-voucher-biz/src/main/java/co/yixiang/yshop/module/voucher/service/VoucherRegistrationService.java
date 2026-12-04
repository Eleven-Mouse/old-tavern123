package co.yixiang.yshop.module.voucher.service;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.module.voucher.controller.vo.VoucherCheckReqVO;
import co.yixiang.yshop.module.voucher.dal.mysql.VoucherRedeemLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** 待核对登记专用，不提供平台核销或抵扣语义。 */
@Service @RequiredArgsConstructor
public class VoucherRegistrationService {
    private final VoucherRegistrationMapper requests;
    private final VoucherRedeemLogMapper logs;
    private final VoucherService vouchers;
    @jakarta.annotation.Resource private VoucherStaffOrderAccessService access;

    public List<Map<String, Object>> capabilities() {
        return List.of(capability("douyin", "抖音", "待核验应用权限、商家授权、POI映射和对账权限"),
                capability("dianping", "大众点评", "待核验本店授权产品线、门店映射及官方SDK合同"),
                capability("meituan", "美团", "待核验餐饮直连授权、门店映射及官方SDK合同"),
                capability("other", "其他平台", "仅支持登记待核对"));
    }
    private Map<String, Object> capability(String platform, String name, String prerequisite) {
        return Map.of("platform", platform, "name", name, "redeemEnabled", false,
                "message", "仅登记待核对，不抵扣", "prerequisite", prerequisite,
                "blocker", "真实核销抵扣未开放：需平台授权及订单冻结保护验收");
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> register(VoucherCheckReqVO req, LoginUser user) {
        requireStaff(user);
        if (!Set.of("douyin", "dianping", "meituan", "other").contains(req.getPlatform())) throw fail("请选择并确认平台");
        Long shop = requests.orderShop(req.getOrderId());
        if (shop == null || user.getShopId() != null && user.getShopId() > 0 && !shop.equals(user.getShopId())) throw fail("无权登记该订单");
        access.requireOrder(user,req.getOrderId());
        String digest = sha(req.getPlatform() + "\n" + req.getVoucherCode() + "\n" + req.getOrderId() + "\n"
                + req.getAmount().stripTrailingZeros().toPlainString() + "\n" + req.getTableSessionId());
        requests.reserve(req.getRequestId(), user.getId(), digest);
        var prior = requests.lock(req.getRequestId());
        if (!Objects.equals(prior.getOperatorId(), user.getId()) || !digest.equals(prior.getDigest())) throw fail("原编号已用于不同登记内容");
        if (prior.getLogId() != null) return project(prior.getLogId());
        String code = sha(req.getVoucherCode()); requests.code(code); requests.lockCode(code);
        var log = vouchers.check(req, user.getId());
        requests.complete(req.getRequestId(), log.getId()); return project(log.getId());
    }

    public Map<String, Object> result(String id, LoginUser user) {
        requireStaff(user);
        var row = requests.find(id);
        if (row == null) return Map.of("status", "NOT_FOUND", "message", "尚未查到登记，重试时必须使用原编号");
        if (!Objects.equals(row.getOperatorId(), user.getId())) throw fail("无权读取其他员工请求");
        return row.getLogId() == null ? Map.of("status", "UNKNOWN", "message", "正在核实登记结果，请勿重复提交") : project(row.getLogId());
    }
    private Map<String, Object> project(Long logId) {
        var log = logs.selectById(logId);
        if (log == null || !Integer.valueOf(5).equals(log.getAction())) throw fail("登记记录异常，请管理员核对");
        return Map.of("status", "REGISTERED", "recordId", logId, "orderId", log.getOrderId(),
                "registeredAmount", log.getAmount(), "deductedAmount", BigDecimal.ZERO,
                "message", "已登记待核对，未核销、未抵扣");
    }
    public void requireStaff(LoginUser user) {
        if (user == null || !Integer.valueOf(2).equals(user.getUserType())) throw fail("仅允许员工操作");
    }
    private String sha(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
    private ServiceException fail(String text) { return new ServiceException(409, text); }
}

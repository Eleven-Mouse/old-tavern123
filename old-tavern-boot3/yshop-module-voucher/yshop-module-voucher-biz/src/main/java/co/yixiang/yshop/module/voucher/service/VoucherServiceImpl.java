package co.yixiang.yshop.module.voucher.service;

import cn.hutool.core.util.StrUtil;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.framework.mybatis.core.query.LambdaQueryWrapperX;
import co.yixiang.yshop.module.voucher.controller.vo.*;
import co.yixiang.yshop.module.voucher.dal.dataobject.*;
import co.yixiang.yshop.module.voucher.dal.mysql.*;
import co.yixiang.yshop.module.voucher.platform.VoucherPlatform;
import co.yixiang.yshop.module.store.api.tablet.TabletSyncApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static co.yixiang.yshop.framework.common.exception.util.ServiceExceptionUtil.exception;
import static co.yixiang.yshop.module.voucher.enums.ErrorCodeConstants.*;

@Service
public class VoucherServiceImpl implements VoucherService {
    private static final int UNUSED = 0, PARTIAL = 1, USED = 2, EXPIRED = 3, PENDING_VERIFY = 5;
    @Resource private VoucherCheckMapper checkMapper;
    @Resource private VoucherRedeemLogMapper logMapper;
    @Resource private VoucherOrderMapper orderMapper;
    @Resource private List<VoucherPlatform> platforms;
    @Resource private TabletSyncApi tabletSyncApi;

    @Override @Transactional(rollbackFor = Exception.class)
    public VoucherCheckDO preCheck(VoucherCheckReqVO reqVO, Long operatorId) {
        VoucherCheckDO check = getOrCreate(reqVO, operatorId);
        validateAvailable(check);
        writeLog(check, reqVO, operatorId, 1, BigDecimal.ZERO, check.getStatus(), check.getStatus(), "预校验");
        return check;
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public VoucherRedeemLogDO check(VoucherCheckReqVO reqVO, Long operatorId) {
        VoucherRedeemLogDO processed = logMapper.selectOne(new LambdaQueryWrapper<VoucherRedeemLogDO>().eq(VoucherRedeemLogDO::getPlatformRequestId, reqVO.getRequestId()));
        if (processed != null) {
            VoucherCheckDO original = checkMapper.selectById(processed.getVoucherCheckId());
            if (!Integer.valueOf(5).equals(processed.getAction()) || !Objects.equals(operatorId, processed.getOperatorId())
                    || !Objects.equals(reqVO.getOrderId(), processed.getOrderId()) || original == null
                    || !Objects.equals(reqVO.getVoucherCode(), original.getVoucherCode())
                    || processed.getAmount().compareTo(reqVO.getAmount()) != 0) throw exception(VOUCHER_ORDER_INVALID);
            return processed;
        }
        if (orderMapper.countUnsettledDineOrder(reqVO.getOrderId()) == 0) throw exception(VOUCHER_ORDER_INVALID);
        VoucherCheckDO check = getOrCreate(reqVO, operatorId);
        validateAvailable(check);
        BigDecimal payable = orderMapper.selectPayable(reqVO.getOrderId());
        if (payable == null || reqVO.getAmount().compareTo(payable) > 0) throw exception(VOUCHER_AMOUNT_INVALID);
        // 当前适配器只有查券占位能力，没有平台核销凭证；登记金额不代表有效抵扣。
        return writeLog(check, reqVO, operatorId, 5, reqVO.getAmount(), check.getStatus(), check.getStatus(),
                "待平台核对，申请金额仅作登记，未抵扣订单");
    }

    @Override @Transactional(rollbackFor = Exception.class)
    public void cancel(VoucherCancelReqVO reqVO, Long operatorId) {
        // 历史记录缺少平台撤销凭证，不能以本地改状态冒充真实撤销。
        throw new co.yixiang.yshop.framework.common.exception.ServiceException(409,
                "历史记录缺少可验证的平台撤销凭证，请在平台核对并联系管理员处理");
    }

    @Override public PageResult<VoucherRedeemLogDO> getPage(VoucherPageReqVO reqVO) {
        return logMapper.selectPage(reqVO, new LambdaQueryWrapperX<VoucherRedeemLogDO>().orderByDesc(VoucherRedeemLogDO::getId));
    }
    @Override public List<VoucherRedeemLogDO> getTodayHistory(Long operatorId) {
        return logMapper.selectList(new LambdaQueryWrapper<VoucherRedeemLogDO>().eq(VoucherRedeemLogDO::getOperatorId, operatorId)
                .ge(VoucherRedeemLogDO::getCreateTime, LocalDate.now().atStartOfDay()).orderByDesc(VoucherRedeemLogDO::getId));
    }
    @Override public Map<String, Object> getStats() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("redeemCount", logMapper.selectRedeemCount());
        result.put("redeemAmount", logMapper.selectRedeemAmount());
        result.put("pendingCount", checkMapper.selectCount(new LambdaQueryWrapper<VoucherCheckDO>().eq(VoucherCheckDO::getVerifyStatus, 0)));
        return result;
    }
    @Override @Transactional(rollbackFor = Exception.class) public int importExcel(List<VoucherImportExcelVO> rows) {
        int count = 0;
        for (VoucherImportExcelVO row : rows) if (StrUtil.isNotBlank(row.getVoucherCode()) && checkMapper.selectOne(new LambdaQueryWrapper<VoucherCheckDO>().eq(VoucherCheckDO::getVoucherCode, row.getVoucherCode())) == null) {
            checkMapper.insert(VoucherCheckDO.builder().voucherCode(row.getVoucherCode()).platform(normalizePlatform(row.getPlatform(), row.getVoucherCode()))
                    .productName(row.getProductName()).voucherAmount(row.getVoucherAmount()).usedAmount(BigDecimal.ZERO).status(UNUSED)
                    .verifyStatus(0).expireTime(row.getExpireTime()).version(0).importBatchNo(UUID.randomUUID().toString().replace("-", "").substring(0, 32)).build()); count++;
        }
        return count;
    }
    @Override @Transactional(rollbackFor = Exception.class) public int expireVouchers() {
        return checkMapper.update(null, new LambdaUpdateWrapper<VoucherCheckDO>().in(VoucherCheckDO::getStatus, UNUSED, PARTIAL, PENDING_VERIFY)
                .lt(VoucherCheckDO::getExpireTime, LocalDateTime.now()).set(VoucherCheckDO::getStatus, EXPIRED));
    }

    private VoucherCheckDO getOrCreate(VoucherCheckReqVO reqVO, Long operatorId) {
        VoucherCheckDO current = checkMapper.selectOne(new LambdaQueryWrapper<VoucherCheckDO>().eq(VoucherCheckDO::getVoucherCode, reqVO.getVoucherCode()));
        if (current != null) return current;
        String platform = normalizePlatform(reqVO.getPlatform(), reqVO.getVoucherCode());
        VoucherPlatform adapter = platforms.stream().filter(item -> item.platform().equals(platform)).findFirst().orElse(null);
        VoucherPlatform.VoucherVerifyResult result = adapter == null ? null : adapter.verify(reqVO.getVoucherCode());
        VoucherCheckDO created = VoucherCheckDO.builder().voucherCode(reqVO.getVoucherCode()).platform(platform)
                .productName(result == null ? "本地待核对" : result.productName()).voucherAmount(result == null || result.amount().signum() == 0 ? reqVO.getAmount() : result.amount())
                .usedAmount(BigDecimal.ZERO).status(PENDING_VERIFY).verifyStatus(0).expireTime(result == null ? null : result.expireTime()).version(0).build();
        checkMapper.insert(created); return created;
    }
    private void validateAvailable(VoucherCheckDO check) {
        if (check.getExpireTime() != null && check.getExpireTime().isBefore(LocalDateTime.now())) throw exception(VOUCHER_EXPIRED);
        if (check.getUsedAmount().compareTo(check.getVoucherAmount()) >= 0 || Integer.valueOf(USED).equals(check.getStatus())) throw exception(VOUCHER_AMOUNT_INVALID);
    }
    private VoucherRedeemLogDO writeLog(VoucherCheckDO check, VoucherCheckReqVO req, Long operatorId, int action, BigDecimal amount, int before, int after, String reason) {
        VoucherRedeemLogDO log = VoucherRedeemLogDO.builder().voucherCheckId(check.getId()).orderId(req.getOrderId()).tableSessionId(req.getTableSessionId())
                .action(action).amount(amount).beforeStatus(before).afterStatus(after).operatorId(operatorId).reason(reason).platformRequestId(req.getRequestId()).build();
        logMapper.insert(log);
        if (action == 2 || action == 3 || action == 5) {
            Long shopId = orderMapper.selectShopId(req.getOrderId());
            if (shopId != null) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override public void afterCommit() { tabletSyncApi.refresh(shopId); }
                });
            }
        }
        return log;
    }
    private String normalizePlatform(String platform, String code) {
        if (StrUtil.isNotBlank(platform) && !"auto".equalsIgnoreCase(platform)) return platform.toLowerCase();
        String value = code.toUpperCase(); return value.startsWith("DY") ? "douyin" : value.startsWith("DP") ? "dianping" : value.startsWith("MT") ? "meituan" : "other";
    }
}

package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.benefit.*;
import co.yixiang.yshop.module.member.dal.mysql.benefit.*;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
public class MemberBatchGiftApiImpl implements MemberBatchGiftApi {
    private final MemberGiftMapper gifts;
    private final MemberBatchGiftUsageMapper usages;
    private final MemberUserMapper members;
    private final MemberBenefitLogMapper logs;

    public BigDecimal consume(Long member, Long order, Long batch, BigDecimal maximum) {
        if (member == null || member <= 0 || maximum.signum() <= 0) return BigDecimal.ZERO;
        var previous = rows(member, order, batch);
        if (!previous.isEmpty()) return used(previous);
        BigDecimal remaining = maximum;
        for (var gift : gifts.selectActiveForUpdate(member)) {
            if (remaining.signum() <= 0) break;
            if (gift.getExpireTime() != null && !gift.getExpireTime().isAfter(LocalDateTime.now())) continue;
            BigDecimal amount = gift.getRemainAmount().min(remaining);
            if (amount.signum() <= 0) continue;
            gift.setRemainAmount(gift.getRemainAmount().subtract(amount));
            if (gift.getRemainAmount().signum() == 0) gift.setStatus(1);
            if (gifts.updateById(gift) != 1) throw invalid();
            var row = new MemberBatchGiftUsageDO();
            row.setMemberId(member); row.setOrderId(order); row.setBatchId(batch); row.setGiftId(gift.getId());
            row.setAmount(amount); row.setReturnedAmount(BigDecimal.ZERO); row.setExpireTime(gift.getExpireTime());
            usages.insert(row); remaining = remaining.subtract(amount);
        }
        BigDecimal result = maximum.subtract(remaining);
        if (result.signum() > 0) {
            if (members.decGiftRemain(member, result) != 1) throw invalid();
            audit(member, order, batch, null, 5, result, "批次促销抵扣");
        }
        return result;
    }

    public BigDecimal retain(Long member, Long order, Long batch, BigDecimal maximum, Long operator) {
        if (member == null || member <= 0) return BigDecimal.ZERO;
        var rows = rows(member, order, batch);
        BigDecimal current = used(rows), remaining = current.subtract(maximum.max(BigDecimal.ZERO)).max(BigDecimal.ZERO);
        if (remaining.signum() == 0) return current;
        var sources = gifts.selectForReturn(member, rows.stream().map(MemberBatchGiftUsageDO::getGiftId).toList())
                .stream().collect(Collectors.toMap(MemberGiftDO::getId, x -> x));
        // 先锁定并校验全部原始来源，不能部分返还后再继续结账。
        for (var row : rows) {
            var gift = sources.get(row.getGiftId());
            if (gift == null || !member.equals(gift.getMemberId())
                    || !Objects.equals(gift.getExpireTime(), row.getExpireTime())) throw invalid();
        }
        BigDecimal returned = remaining, usable = BigDecimal.ZERO, expiredRemainder = BigDecimal.ZERO;
        for (var row : rows) {
            BigDecimal amount = row.getAmount().subtract(row.getReturnedAmount()).min(remaining);
            if (amount.signum() <= 0) continue;
            var gift = sources.get(row.getGiftId());
            if (gift.getRemainAmount().add(amount).compareTo(gift.getAmount()) > 0) throw invalid();
            boolean active = gift.getExpireTime() == null || gift.getExpireTime().isAfter(LocalDateTime.now());
            if (!active && Integer.valueOf(0).equals(gift.getStatus())) expiredRemainder = expiredRemainder.add(gift.getRemainAmount());
            gift.setRemainAmount(gift.getRemainAmount().add(amount)); gift.setStatus(active ? 0 : 2);
            row.setReturnedAmount(row.getReturnedAmount().add(amount));
            if (gifts.updateById(gift) != 1 || usages.updateById(row) != 1) throw invalid();
            if (active) usable = usable.add(amount);
            remaining = remaining.subtract(amount);
        }
        if (remaining.signum() != 0) throw invalid();
        if (expiredRemainder.signum() > 0 && members.decGiftRemain(member, expiredRemainder) != 1) throw invalid();
        if (usable.signum() > 0 && members.incGiftRemain(member, usable) != 1) throw invalid();
        audit(member, order, batch, operator, 6, returned, "批次调整按原来源返还；其中可用=" + usable);
        return current.subtract(returned);
    }

    @Override
    public void reassignOrder(Long sourceOrderId, Long targetOrderId) {
        usages.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<MemberBatchGiftUsageDO>()
                .eq(MemberBatchGiftUsageDO::getOrderId, sourceOrderId)
                .set(MemberBatchGiftUsageDO::getOrderId, targetOrderId));
    }

    private List<MemberBatchGiftUsageDO> rows(Long member, Long order, Long batch) {
        // 同一批次由外层桌台锁保护；先锁流水会与其他桌的权益行锁形成死锁，原始权益仍须加行锁。
        return usages.selectList(new LambdaQueryWrapper<MemberBatchGiftUsageDO>()
                .eq(MemberBatchGiftUsageDO::getMemberId, member).eq(MemberBatchGiftUsageDO::getOrderId, order)
                .eq(MemberBatchGiftUsageDO::getBatchId, batch).orderByAsc(MemberBatchGiftUsageDO::getGiftId));
    }
    private BigDecimal used(List<MemberBatchGiftUsageDO> rows) {
        return rows.stream().map(x -> x.getAmount().subtract(x.getReturnedAmount())).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
    private void audit(Long member, Long order, Long batch, Long operator, int type, BigDecimal amount, String text) {
        var log = new MemberBenefitLogDO(); log.setMemberId(member); log.setOrderId(order); log.setOperatorId(operator);
        log.setBenefitType(type); log.setValue(amount.toPlainString()); log.setRemark(text + "；批次=" + batch); logs.insert(log);
    }
    private ServiceException invalid() { return new ServiceException(409, "批次促销权益来源或金额不一致，请联系管理员核对"); }
}

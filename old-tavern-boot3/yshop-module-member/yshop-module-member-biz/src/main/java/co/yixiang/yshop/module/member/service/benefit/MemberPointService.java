package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.module.member.api.benefit.MemberPointApi;
import co.yixiang.yshop.module.member.dal.dataobject.operation.MemberPointLogDO;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.operation.MemberPointLogMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class MemberPointService implements MemberPointApi {
    @Resource private MemberUserMapper users;
    @Resource private MemberPointLogMapper logs;
    @Resource private ObjectMapper json;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void lockAccount(Long memberId) { lockExisting(memberId); }

    public MemberUserDO lockMember(Long id) {
        MemberUserDO member = lockExisting(id);
        if (!Integer.valueOf(0).equals(member.getStatus())) throw fail("会员已停用");
        return member;
    }
    private MemberUserDO lockExisting(Long id) {
        MemberUserDO member = users.selectOne(new LambdaQueryWrapper<MemberUserDO>().eq(MemberUserDO::getId, id).last("FOR UPDATE"));
        if (member == null) throw fail("会员不存在");
        return member;
    }

    public long balance(MemberUserDO member) {
        try {
            long value = member.getIntegral() == null ? 0 : member.getIntegral().longValueExact();
            if (value < 0) throw fail("历史积分异常，请先核对，不能自动清零");
            return value;
        } catch (ArithmeticException ex) { throw fail("历史积分不是有效整数，请先核对"); }
    }

    private void opening(MemberUserDO member) {
        if (logs.selectCount(new LambdaQueryWrapper<MemberPointLogDO>().eq(MemberPointLogDO::getMemberId, member.getId())) != 0) { verifyBalance(member); return; }
        long value = balance(member);
        append(member.getId(), "opening_" + member.getId(), value, 0, value, value, null, "[]", "历史期初积分", null);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long grant(Long memberId, long points, String requestId, String reason, Long sourceId, Long operatorId) {
        throw fail("赠送积分必须设置到期时间");
    }

    @Transactional(rollbackFor = Exception.class)
    public Long grant(Long memberId, long points, String requestId, String reason, Long sourceId, Long operatorId, LocalDateTime expireTime) {
        if (points <= 0 || points > 100000000) throw fail("赠送积分必须是有效正整数");
        MemberUserDO member = lockMember(memberId);
        MemberPointLogDO previous = previous(requestId, memberId, points, reason, sourceId);
        if (previous != null) {
            if (!Objects.equals(previous.getExpireTime(), expireTime)) throw fail("同一赠送请求的到期时间不能修改");
            return previous.getId();
        }
        if (expireTime == null || !expireTime.isAfter(LocalDateTime.now())) throw fail("赠送积分有效期必须晚于当前时间");
        opening(member);
        settleExpired(member);
        long before = balance(member), after = Math.addExact(before, points);
        writeBalance(memberId, after);
        var grant = append(memberId, requestId, points, before, after, points, sourceId, "[]", reason, operatorId);
        grant.setExpireTime(expireTime); logs.updateById(grant);
        return grant.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long consume(Long memberId, long points, String requestId, String reason, Long operatorId) {
        if (points <= 0) throw fail("兑换积分必须大于零");
        MemberUserDO member = lockMember(memberId);
        MemberPointLogDO previous = previous(requestId, memberId, -points, reason, null);
        if (previous != null) return previous.getId();
        opening(member);
        settleExpired(member);
        long before = balance(member);
        if (overview(member).available() < points) throw fail("可用兑礼积分不足，过期及待补期限积分不可兑换");
        long pending = points;
        List<Allocation> allocation = new ArrayList<>();
        for (var lot : logs.selectList(new LambdaQueryWrapper<MemberPointLogDO>().eq(MemberPointLogDO::getMemberId, memberId)
                .gt(MemberPointLogDO::getRemaining, 0).gt(MemberPointLogDO::getExpireTime, LocalDateTime.now())
                .orderByAsc(MemberPointLogDO::getExpireTime).orderByAsc(MemberPointLogDO::getId))) {
            long used = Math.min(pending, lot.getRemaining());
            remaining(lot.getId(), lot.getRemaining() - used);
            allocation.add(new Allocation(lot.getId(), used)); pending -= used;
            if (pending == 0) break;
        }
        if (pending != 0) throw fail("积分汇总与来源流水不一致，请核对");
        writeBalance(memberId, before - points);
        return append(memberId, requestId, -points, before, before - points, 0, null, encode(allocation), reason, operatorId).getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refund(Long memberId, Long debitId, String requestId, String reason, Long operatorId) {
        MemberUserDO member = lockExisting(memberId);
        var debit = logs.selectById(debitId);
        if (debit == null || !memberId.equals(debit.getMemberId()) || debit.getDelta() >= 0 || "[]".equals(debit.getAllocations())) throw fail("原兑换积分流水不存在");
        if (previous(requestId, memberId, -debit.getDelta(), reason, debitId) != null) return;
        verifyBalance(member);
        if (logs.selectCount(new LambdaQueryWrapper<MemberPointLogDO>().eq(MemberPointLogDO::getSourceId, debitId).eq(MemberPointLogDO::getAllocations, "REFUND")) > 0) throw fail("该兑换积分已经返还");
        for (var allocation : allocations(debit.getAllocations())) {
            var lot = logs.selectById(allocation.logId());
            if (lot == null || !memberId.equals(lot.getMemberId())) throw fail("原积分来源缺失，请人工核对");
            remaining(lot.getId(), Math.addExact(lot.getRemaining(), allocation.points()));
        }
        long before = balance(member), after = Math.subtractExact(before, debit.getDelta());
        writeBalance(memberId, after);
        append(memberId, requestId, -debit.getDelta(), before, after, 0, debitId, "REFUND", reason, operatorId);
        member.setIntegral(BigDecimal.valueOf(after));
        settleExpired(member);
    }

    @Transactional(rollbackFor = Exception.class)
    public void revoke(Long memberId, Long grantId, long points, String requestId, String reason, Long operatorId) {
        MemberUserDO member = lockExisting(memberId);
        if (points <= 0) throw fail("冲正积分必须大于零");
        if (previous(requestId, memberId, -points, reason, grantId) != null) return;
        verifyBalance(member);
        var grant = logs.selectById(grantId);
        if (grant == null || !memberId.equals(grant.getMemberId()) || grant.getDelta() <= 0 || grant.getRemaining() < points
                || grant.getOperatorId() == null || balance(member) < points) throw fail("原赠送剩余积分不足或非人工赠送，请核对已兑换记录");
        remaining(grantId, grant.getRemaining() - points);
        long before = balance(member);
        writeBalance(memberId, before - points);
        append(memberId, requestId, -points, before, before - points, 0, grantId, "[]", reason, operatorId);
    }

    private MemberPointLogDO previous(String requestId, Long memberId, long delta, String reason, Long sourceId) {
        var old = logs.selectOne(MemberPointLogDO::getRequestId, requestId);
        if (old != null && (!Objects.equals(old.getMemberId(), memberId) || old.getDelta() != delta
                || !Objects.equals(old.getReason(), reason) || !Objects.equals(old.getSourceId(), sourceId))) throw fail("请求编号已用于其他积分操作");
        return old;
    }

    public record PointOverview(long available, long pending, List<MemberPointLogDO> lots) {}

    public PointOverview overview(MemberUserDO member) {
        var lots = logs.selectList(new LambdaQueryWrapper<MemberPointLogDO>().eq(MemberPointLogDO::getMemberId, member.getId())
                .gt(MemberPointLogDO::getRemaining, 0).orderByAsc(MemberPointLogDO::getExpireTime).orderByAsc(MemberPointLogDO::getId));
        long available = 0, pending = 0;
        var now = LocalDateTime.now();
        for (var lot : lots) {
            if (lot.getExpireTime() == null) pending = Math.addExact(pending, lot.getRemaining());
            else if (lot.getExpireTime().isAfter(now)) available = Math.addExact(available, lot.getRemaining());
        }
        if (lots.isEmpty() && logs.selectCount(new LambdaQueryWrapper<MemberPointLogDO>().eq(MemberPointLogDO::getMemberId, member.getId())) == 0)
            pending = balance(member);
        return new PointOverview(available, pending, lots);
    }

    @Transactional(rollbackFor = Exception.class)
    public void setExpiry(Long memberId, Long grantId, LocalDateTime expireTime, String reason, Long operatorId) {
        var member = lockExisting(memberId);
        opening(member);
        var grant = logs.selectById(grantId);
        if (grant == null || !memberId.equals(grant.getMemberId()) || grant.getDelta() <= 0)
            throw fail("待补期限积分来源不存在或已用完");
        if (grant.getExpireTime() != null) {
            if (Objects.equals(expireTime, grant.getExpireTime()) && Objects.equals(reason, grant.getExpiryReason())
                    && Objects.equals(operatorId, grant.getExpiryOperatorId())) return;
            throw fail("该笔积分已设置期限，请刷新核对");
        }
        if (grant.getRemaining() <= 0) throw fail("该笔历史积分已用完，无需补设期限");
        if (expireTime == null || !expireTime.isAfter(LocalDateTime.now())) throw fail("积分到期时间必须晚于当前时间");
        grant.setExpireTime(expireTime); grant.setExpiryOperatorId(operatorId); grant.setExpiryReason(reason);
        grant.setExpirySetTime(LocalDateTime.now()); logs.updateById(grant);
    }

    @Transactional(rollbackFor = Exception.class)
    public void prepareHistory(Long memberId) {
        opening(lockExisting(memberId));
    }

    private void settleExpired(MemberUserDO member) {
        var now = LocalDateTime.now();
        for (var lot : logs.selectList(new LambdaQueryWrapper<MemberPointLogDO>().eq(MemberPointLogDO::getMemberId, member.getId())
                .gt(MemberPointLogDO::getRemaining, 0).le(MemberPointLogDO::getExpireTime, now).orderByAsc(MemberPointLogDO::getId))) {
            long before = balance(member), expired = lot.getRemaining(), after = Math.subtractExact(before, expired);
            remaining(lot.getId(), 0);
            writeBalance(member.getId(), after);
            append(member.getId(), "expire_" + java.util.UUID.randomUUID().toString().replace("-", ""), -expired,
                    before, after, 0, lot.getId(), "EXPIRE", "积分到期失效", null);
            member.setIntegral(BigDecimal.valueOf(after));
        }
    }

    private void writeBalance(Long memberId, long value) {
        if (value < 0 || value > 999999999999999L) throw fail("积分超过有效范围，请核对");
        if (users.update(null, new LambdaUpdateWrapper<MemberUserDO>().eq(MemberUserDO::getId, memberId)
                .set(MemberUserDO::getIntegral, BigDecimal.valueOf(value))) != 1) throw fail("积分更新失败");
    }
    private void verifyBalance(MemberUserDO member) {
        long total = 0;
        for (var log : logs.selectList(new LambdaQueryWrapper<MemberPointLogDO>().eq(MemberPointLogDO::getMemberId, member.getId()))) total = Math.addExact(total, log.getRemaining());
        if (total != balance(member)) throw fail("积分汇总与来源流水不一致，请先核对");
    }
    private void remaining(Long id, long value) {
        if (logs.update(null, new LambdaUpdateWrapper<MemberPointLogDO>().eq(MemberPointLogDO::getId, id).set(MemberPointLogDO::getRemaining, value)) != 1) throw fail("积分来源更新失败");
    }
    private MemberPointLogDO append(Long memberId, String requestId, long delta, long before, long after, long remaining,
                                    Long sourceId, String allocations, String reason, Long operatorId) {
        var log = new MemberPointLogDO();
        log.setMemberId(memberId); log.setRequestId(requestId); log.setDelta(delta); log.setBeforePoints(before); log.setAfterPoints(after);
        log.setRemaining(remaining); log.setSourceId(sourceId); log.setAllocations(allocations); log.setReason(reason);
        log.setOperatorId(operatorId); log.setCreateTime(LocalDateTime.now()); logs.insert(log); return log;
    }
    private record Allocation(Long logId, long points) {}
    private String encode(List<Allocation> allocation) {
        try { return json.writeValueAsString(allocation); } catch (Exception ex) { throw fail("积分来源保存失败"); }
    }
    private List<Allocation> allocations(String value) {
        try { return json.readValue(value, new TypeReference<List<Allocation>>() {}); } catch (Exception ex) { throw fail("积分来源读取失败"); }
    }
    private ServiceException fail(String message) { return new ServiceException(409, message); }
}

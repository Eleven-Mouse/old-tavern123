package co.yixiang.yshop.module.member.api.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.operation.*;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitLogDO;
import co.yixiang.yshop.module.member.dal.mysql.operation.*;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitLogMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
public class MemberDrinkBenefitApiImpl implements MemberDrinkBenefitApi {
    @Resource private MemberDrinkGrantMapper grants;
    @Resource private MemberDrinkUseMapper uses;
    @Resource private MemberBenefitLogMapper logMapper;

    @Override
    public List<DrinkBenefit> available(Long memberId, Long orderId, Long productId) {
        if (memberId == null || memberId <= 0 || productId == null || productId <= 0) return List.of();
        return grants.selectList(new LambdaQueryWrapper<MemberDrinkGrantDO>().eq(MemberDrinkGrantDO::getMemberId, memberId)
                .eq(MemberDrinkGrantDO::getProductId, productId).gt(MemberDrinkGrantDO::getRemaining, 0)
                .gt(MemberDrinkGrantDO::getExpireTime, LocalDateTime.now()).orderByAsc(MemberDrinkGrantDO::getExpireTime)).stream()
                .map(grant -> new DrinkBenefit(grant.getId(), grant.getName() + "（剩余" + grant.getRemaining() + "杯）")).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void redeem(Long memberId, Long orderId, Long productId, Long grantId, Long operatorId, String productName) {
        redeem(memberId, orderId, productId, grantId, operatorId, productName, "legacy_" + orderId, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void redeem(Long memberId, Long orderId, Long productId, Long grantId, Long operatorId, String productName, String requestId, Long batchId) {
        var grant = grants.selectOne(new LambdaQueryWrapper<MemberDrinkGrantDO>().eq(MemberDrinkGrantDO::getId, grantId).last("FOR UPDATE"));
        var old = uses.selectOne(MemberDrinkUseDO::getRequestId, requestId);
        if (old != null) {
            if (!Objects.equals(old.getMemberId(), memberId) || !Objects.equals(old.getGrantId(), grantId) || !Objects.equals(old.getOrderId(), orderId)) throw fail();
            return;
        }
        if (grant == null || !Objects.equals(grant.getMemberId(), memberId) || !Objects.equals(grant.getProductId(), productId)
                || grant.getRemaining() <= 0 || !grant.getExpireTime().isAfter(LocalDateTime.now())) throw fail();
        grant.setRemaining(grant.getRemaining() - 1); grants.updateById(grant);
        var usage = new MemberDrinkUseDO(); usage.setRequestId(requestId); usage.setGrantId(grantId); usage.setOrderId(orderId);
        usage.setMemberId(memberId); usage.setBatchId(batchId); usage.setReturned(0); uses.insert(usage);
        var log = new MemberBenefitLogDO(); log.setMemberId(memberId); log.setOrderId(orderId); log.setBenefitConfigId(grant.getConfigId());
        log.setBenefitType(2); log.setOperatorId(operatorId); log.setValue(grant.getName()); log.setRemark("会员个人赠饮核销，来源=" + grantId); logMapper.insert(log);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnForCancellation(Long orderId, Long batchId) {
        var records = uses.selectList(new LambdaQueryWrapper<MemberDrinkUseDO>().eq(MemberDrinkUseDO::getOrderId, orderId)
                .eq(batchId != null, MemberDrinkUseDO::getBatchId, batchId).eq(MemberDrinkUseDO::getReturned, 0).orderByAsc(MemberDrinkUseDO::getGrantId));
        restore(records);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void attachItem(String requestId, Long itemId) {
        if (uses.update(null, new LambdaUpdateWrapper<MemberDrinkUseDO>().eq(MemberDrinkUseDO::getRequestId, requestId)
                .isNull(MemberDrinkUseDO::getGiftItemId).set(MemberDrinkUseDO::getGiftItemId, itemId)) != 1) throw fail();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnForItem(Long orderId, Long itemId) {
        restore(uses.selectList(new LambdaQueryWrapper<MemberDrinkUseDO>().eq(MemberDrinkUseDO::getOrderId, orderId)
                .eq(MemberDrinkUseDO::getGiftItemId, itemId).eq(MemberDrinkUseDO::getReturned, 0)));
    }

    @Override
    public void reassignOrder(Long sourceOrderId, Long targetOrderId) {
        uses.update(null, new LambdaUpdateWrapper<MemberDrinkUseDO>()
                .eq(MemberDrinkUseDO::getOrderId, sourceOrderId)
                .set(MemberDrinkUseDO::getOrderId, targetOrderId));
    }

    @Override
    public void reassignItem(Long sourceOrderId, Long targetOrderId, Long sourceBatchId,
                             Long targetBatchId, Long sourceItemId, Long targetItemId) {
        uses.update(null, new LambdaUpdateWrapper<MemberDrinkUseDO>()
                .eq(MemberDrinkUseDO::getOrderId, sourceOrderId)
                .eq(MemberDrinkUseDO::getBatchId, sourceBatchId)
                .eq(MemberDrinkUseDO::getGiftItemId, sourceItemId)
                .set(MemberDrinkUseDO::getOrderId, targetOrderId)
                .set(MemberDrinkUseDO::getBatchId, targetBatchId)
                .set(MemberDrinkUseDO::getGiftItemId, targetItemId));
    }

    @Override
    public boolean hasUsage(Long orderId, Long itemId) {
        return uses.selectCount(new LambdaQueryWrapper<MemberDrinkUseDO>()
                .eq(MemberDrinkUseDO::getOrderId, orderId)
                .eq(MemberDrinkUseDO::getGiftItemId, itemId)
                .eq(MemberDrinkUseDO::getReturned, 0)) > 0;
    }

    private void restore(List<MemberDrinkUseDO> records) {
        for (var usage : records) {
            var grant = grants.selectOne(new LambdaQueryWrapper<MemberDrinkGrantDO>().eq(MemberDrinkGrantDO::getId, usage.getGrantId()).last("FOR UPDATE"));
            if (grant == null) throw fail();
            if (uses.update(null, new LambdaUpdateWrapper<MemberDrinkUseDO>().eq(MemberDrinkUseDO::getId, usage.getId()).eq(MemberDrinkUseDO::getReturned, 0).set(MemberDrinkUseDO::getReturned, 1)) == 1) {
                if (grant.getRemaining() >= grant.getQuantity()) throw fail();
                grant.setRemaining(grant.getRemaining() + 1); grants.updateById(grant);
            }
        }
    }
    private RuntimeException fail() { return new co.yixiang.yshop.framework.common.exception.ServiceException(409, "个人赠饮权益不可用或来源不一致"); }
}

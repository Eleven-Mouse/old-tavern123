package co.yixiang.yshop.module.score.service.scoreorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.member.api.benefit.MemberPointApi;
import co.yixiang.yshop.module.score.dal.dataobject.offline.*;
import co.yixiang.yshop.module.score.dal.dataobject.scoreproduct.ScoreProductDO;
import co.yixiang.yshop.module.score.dal.mysql.offline.*;
import co.yixiang.yshop.module.score.dal.mysql.scoreproduct.ScoreProductMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Objects;

@Service
public class OfflineRedemptionService {
    @Resource private OfflineRedemptionMapper redemptions;
    @Resource private ScoreProductMapper products;
    @Resource private GiftStockLogMapper stockLogs;
    @Resource private MemberPointApi points;
    @Resource private com.fasterxml.jackson.databind.ObjectMapper json;

    @Transactional(rollbackFor = Exception.class)
    public Long saveGift(co.yixiang.yshop.module.score.controller.admin.scoreorder.OfflineRedemptionController.GiftSave req, Long operatorId) {
        String payload;
        try { payload = json.writeValueAsString(req); } catch (Exception ex) { throw fail("礼品配置保存失败"); }
        var previous = stockLogs.selectOne(GiftStockLogDO::getRequestId, req.requestId());
        if (previous != null) {
            if (!payload.equals(previous.getPayload())) throw fail("请求编号已用于其他礼品配置");
            return previous.getProductId();
        }
        var product = req.id() == null ? new ScoreProductDO() : products.selectOne(new LambdaQueryWrapper<ScoreProductDO>().eq(ScoreProductDO::getId, req.id()).last("FOR UPDATE"));
        if (product == null || req.id() != null && !Objects.equals(product.getStock(), req.expectedStock())) throw fail("礼品库存已变化，请重新加载后调整");
        int before = req.id() == null ? 0 : product.getStock();
        product.setTitle(req.title().trim()); product.setImage(req.image() == null ? "" : req.image()); product.setScore(req.score()); product.setStock(req.stock()); product.setIsSwitch(req.isSwitch());
        if (req.id() == null) {
            product.setImages(java.util.List.of()); product.setDesc(""); product.setSales(0); product.setWeigh(0); products.insert(product);
        } else products.updateById(product);
        var log = new GiftStockLogDO(); log.setProductId(product.getId()); log.setRequestId(req.requestId()); log.setPayload(payload);
        log.setQuantity(req.stock() - before); log.setReason(req.reason()); log.setOperatorId(operatorId); log.setCreateTime(LocalDateTime.now()); stockLogs.insert(log);
        return product.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long redeem(String requestId, Long memberId, Long productId, int quantity, String reason, Long operatorId) {
        if (quantity <= 0 || quantity > 10000) throw fail("兑换数量必须为有效正整数");
        points.lockAccount(memberId);
        var old = redemptions.selectOne(OfflineRedemptionDO::getRequestId, requestId);
        if (old != null) {
            if (!memberId.equals(old.getMemberId()) || !productId.equals(old.getProductId()) || quantity != old.getQuantity() || !Objects.equals(reason, old.getReason())) throw fail("请求编号已用于其他兑换");
            return old.getId();
        }
        var product = products.selectOne(new LambdaQueryWrapper<ScoreProductDO>().eq(ScoreProductDO::getId, productId).last("FOR UPDATE"));
        if (product == null || !Integer.valueOf(1).equals(product.getIsSwitch()) || product.getScore() == null || product.getScore() <= 0) throw fail("礼品不存在、已下架或积分价格无效");
        if (product.getStock() == null || product.getStock() < quantity) throw fail("礼品库存不足");
        var order = new OfflineRedemptionDO();
        order.setRequestId(requestId); order.setMemberId(memberId); order.setProductId(productId); order.setTitle(product.getTitle()); order.setQuantity(quantity);
        order.setUnitPoints(product.getScore()); order.setTotalPoints(Math.multiplyExact((long) quantity, product.getScore()));
        order.setStatus(0); order.setReason(reason); order.setOperatorId(operatorId); order.setCreateTime(LocalDateTime.now()); order.setRestocked(false);
        redemptions.insert(order);
        order.setPointLogId(points.consume(memberId, order.getTotalPoints(), "redeem_" + requestId, "线下兑礼#" + order.getId(), operatorId));
        if (products.decStockIncSales(quantity, productId) != 1) throw fail("礼品库存变化，请重新核对");
        redemptions.updateById(order); stock(order, -quantity, "线下兑礼", operatorId);
        return order.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deliver(Long id, Long operatorId) {
        var order = lock(id);
        if (Integer.valueOf(1).equals(order.getStatus())) return;
        if (!Integer.valueOf(0).equals(order.getStatus())) throw fail("该兑换不能确认交付");
        order.setStatus(1); order.setDeliveryTime(LocalDateTime.now()); order.setDeliveryOperatorId(operatorId); redemptions.updateById(order);
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id, String reason, boolean returned, boolean restock, Long operatorId) {
        var order = lock(id);
        int target = returned ? 3 : 2;
        if (Integer.valueOf(target).equals(order.getStatus())) {
            if (!Objects.equals(reason, order.getCancelReason()) || !Objects.equals(restock, order.getRestocked())) throw fail("原处理内容不同，请核对兑换记录");
            return;
        }
        if (!Integer.valueOf(returned ? 1 : 0).equals(order.getStatus())) throw fail("只有待交付可撤销，已交付须核对实物退礼");
        if (!returned && !restock) throw fail("待交付撤销须返还礼品库存");
        points.lockAccount(order.getMemberId());
        if (restock) {
            var product = products.selectOne(new LambdaQueryWrapper<ScoreProductDO>().eq(ScoreProductDO::getId, order.getProductId()).last("FOR UPDATE"));
            if (product == null) throw fail("原礼品缺失，无法恢复库存，请人工核对");
            if (products.update(null, new LambdaUpdateWrapper<ScoreProductDO>().eq(ScoreProductDO::getId, product.getId())
                    .set(ScoreProductDO::getStock, Math.addExact(product.getStock(), order.getQuantity()))
                    .set(ScoreProductDO::getSales, Math.max(0, product.getSales() - order.getQuantity()))) != 1) throw fail("礼品库存恢复失败");
            stock(order, order.getQuantity(), returned ? "实物退礼入库" : "撤销兑换", operatorId);
        }
        points.refund(order.getMemberId(), order.getPointLogId(), "redeem_return_" + order.getRequestId(), "退还兑礼积分#" + id, operatorId);
        order.setStatus(target); order.setCancelReason(reason); order.setRestocked(restock); redemptions.updateById(order);
    }
    private OfflineRedemptionDO lock(Long id) {
        var order = redemptions.selectOne(new LambdaQueryWrapper<OfflineRedemptionDO>().eq(OfflineRedemptionDO::getId, id).last("FOR UPDATE"));
        if (order == null) throw fail("兑换记录不存在"); return order;
    }
    private void stock(OfflineRedemptionDO order, int quantity, String reason, Long operatorId) {
        var log = new GiftStockLogDO(); log.setRedemptionId(order.getId()); log.setProductId(order.getProductId()); log.setQuantity(quantity);
        log.setReason(reason); log.setOperatorId(operatorId); log.setCreateTime(LocalDateTime.now()); stockLogs.insert(log);
    }
    private ServiceException fail(String message) { return new ServiceException(409, message); }
}

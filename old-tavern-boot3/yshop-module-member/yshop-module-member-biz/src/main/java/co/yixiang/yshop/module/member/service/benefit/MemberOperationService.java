package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.member.controller.admin.operation.MemberOperationReqVO;
import co.yixiang.yshop.module.member.controller.admin.user.vo.UserPageReqVO;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberGiftCreateReqVO;
import co.yixiang.yshop.module.member.dal.dataobject.operation.*;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.*;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.operation.*;
import co.yixiang.yshop.module.member.dal.mysql.benefit.*;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.order.api.attribution.CustomerOwnerApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class MemberOperationService {
    @Resource private MemberOperationMapper operations;
    @Resource private MemberQualificationMapper qualifications;
    @Resource private MemberLevelMapper levels;
    @Resource private MemberTagMapper tags;
    @Resource private MemberUserMapper users;
    @Resource private MemberBenefitConfigMapper configs;
    @Resource private MemberDrinkGrantMapper drinks;
    @Resource private MemberGiftService gifts;
    @Resource private MemberPointService points;
    @Resource private ObjectMapper json;
    @Resource private MemberPointLogMapper pointLogs;
    @Resource private MemberGiftMapper giftMapper;
    @Resource private MemberPerformanceMapper performance;
    @Resource private CustomerOwnerApi customerOwner;

    @Transactional(rollbackFor = Exception.class)
    public Long refund(co.yixiang.yshop.module.member.controller.admin.operation.MemberOperationController.Refund req, Long operatorId) {
        var source = operations.selectById(req.operationId());
        if (source == null || !List.of("OPEN", "RENEW", "ADJUST", "GIFT").contains(source.getAction())) throw fail("原会员开通或赠送操作不存在");
        points.lockAccount(source.getMemberId());
        String payload = encode(req);
        var previous = operations.selectOne(new LambdaQueryWrapper<MemberOperationDO>()
                .eq(MemberOperationDO::getRequestId, req.requestId()).last("FOR UPDATE"));
        if (previous != null) {
            if (!payload.equals(previous.getPayload()) || !"REFUND".equals(previous.getAction())) throw fail("请求编号已用于其他操作");
            return previous.getId();
        }
        MemberOperationReqVO original;
        try { original = json.readValue(source.getPayload(), MemberOperationReqVO.class); } catch (Exception ex) { throw fail("原开通内容无法读取，请人工核对"); }
        BigDecimal refunded = refunded(source.getId(), true);
        if (req.amount().add(refunded).compareTo(original.getPaidAmount()) > 0) throw fail("累计退款不能超过原开通实收");
        if (req.amount().signum() > 0 && (!req.actualRefundConfirmed() || req.receipt() == null || req.receipt().isBlank())) throw fail("请先核对实际商户退款并填写凭证；本接口不会自动退款");
        var qualification = qualifications.selectOne(new LambdaQueryWrapper<MemberQualificationDO>()
                .eq(MemberQualificationDO::getId, source.getMemberId()).last("FOR UPDATE"));
        if (req.version() != (qualification == null ? 0 : qualification.getVersion())) throw fail("会员已变化，请刷新核对");
        var operation = new MemberOperationDO(); operation.setRequestId(req.requestId()); operation.setMemberId(source.getMemberId()); operation.setAction("REFUND");
        operation.setSourceId(source.getId()); operation.setPayload(payload); operation.setBeforePayload(encode(get(source.getMemberId(), false)));
        operation.setOperatorId(operatorId); operation.setCreateTime(LocalDateTime.now()); operations.insert(operation);
        var originalPerformance = performance.selectOne(new LambdaQueryWrapper<MemberPerformanceDO>()
                .eq(MemberPerformanceDO::getOperationId, source.getId()).last("FOR UPDATE"));
        if (originalPerformance != null && req.amount().signum() > 0) {
            savePerformance(operation, originalPerformance.getShopId(), originalPerformance.getEmployeeId(), originalPerformance.getEmployeeName(), req.amount().negate(), source.getId());
        }
        if (req.revokeUnused()) {
            var gift = giftMapper.selectOne(new LambdaQueryWrapper<MemberGiftDO>().eq(MemberGiftDO::getRequestId, "member_" + original.getRequestId()).last("FOR UPDATE"));
            if (gift != null && gift.getRemainAmount().signum() > 0) {
                if (gift.getAmount().compareTo(gift.getRemainAmount()) != 0) throw fail("额度已部分使用或被订单占用，请保留权益并人工核对，不自动追扣");
                if (Integer.valueOf(0).equals(gift.getStatus()) && users.decGiftRemain(source.getMemberId(), gift.getRemainAmount()) != 1) throw fail("额度撤销失败");
                gift.setRemainAmount(BigDecimal.ZERO); gift.setStatus(3); giftMapper.updateById(gift);
            }
            var pointGrant = pointLogs.selectOne(MemberPointLogDO::getRequestId, "member_" + original.getRequestId());
            if (pointGrant != null && pointGrant.getRemaining() > 0) points.revoke(source.getMemberId(), pointGrant.getId(), pointGrant.getRemaining(), "refund_" + req.requestId(), req.reason(), operatorId);
            for (var grant : drinks.selectList(new LambdaQueryWrapper<MemberDrinkGrantDO>().eq(MemberDrinkGrantDO::getOperationId, source.getId()).orderByAsc(MemberDrinkGrantDO::getId).last("FOR UPDATE"))) {
                if (grant.getRemaining() > 0 && !grant.getRemaining().equals(grant.getQuantity())) throw fail("赠饮已部分使用或被订单占用，请保留权益并人工核对");
                grant.setRemaining(0); drinks.updateById(grant);
            }
        }
        if (req.cancelQualification()) {
            if (qualification == null || !source.getId().equals(qualification.getOperationId())) throw fail("当前资格已被后续操作调整，不能终止其他来源资格");
            qualification.setLevelId(null); qualification.setLevelName("普通会员"); qualification.setDiscount(BigDecimal.ONE); qualification.setExpireTime(LocalDateTime.now());
            qualification.setOperationId(operation.getId()); users.updateLevelId(source.getMemberId(), null);
        }
        if (qualification != null) { qualification.setVersion(qualification.getVersion() + 1); qualifications.updateById(qualification); }
        return operation.getId();
    }

    @Transactional(readOnly = true)
    public BigDecimal refundRemaining(Long operationId) {
        var source = operations.selectById(operationId);
        if (source == null || !List.of("OPEN", "RENEW", "ADJUST", "GIFT").contains(source.getAction())) throw fail("原会员开通或赠送操作不存在");
        try {
            var original = json.readValue(source.getPayload(), MemberOperationReqVO.class);
            return original.getPaidAmount().subtract(refunded(operationId, false)).max(BigDecimal.ZERO);
        } catch (ServiceException ex) { throw ex; }
        catch (Exception ex) { throw fail("原开通内容无法读取，请人工核对"); }
    }

    private BigDecimal refunded(Long sourceId, boolean lock) {
        var query = new LambdaQueryWrapper<MemberOperationDO>().eq(MemberOperationDO::getSourceId, sourceId).eq(MemberOperationDO::getAction, "REFUND");
        if (lock) query.last("FOR UPDATE");
        BigDecimal result = BigDecimal.ZERO;
        for (var row : operations.selectList(query)) {
            try { result = result.add(json.readValue(row.getPayload(), co.yixiang.yshop.module.member.controller.admin.operation.MemberOperationController.Refund.class).amount()); }
            catch (Exception ex) { throw fail("历史退款内容无法读取，请人工核对"); }
        }
        return result;
    }

    public record ExpiryReminder(String kind, co.yixiang.yshop.module.member.service.benefit.dto.MemberGiftExpiryReminderDTO benefit) {}
    public List<ExpiryReminder> reminders(Integer days) {
        if (days != null && !List.of(0, 3, 7).contains(days)) throw fail("提醒节点只支持当天、3天和7天");
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = days == null || days == 0 ? now : now.toLocalDate().plusDays(days).atStartOfDay();
        LocalDateTime end = days == null ? now.toLocalDate().plusDays(8).atStartOfDay() : start.toLocalDate().plusDays(1).atStartOfDay();
        List<ExpiryReminder> result = new ArrayList<>();
        for (var q : qualifications.selectList(new LambdaQueryWrapper<MemberQualificationDO>().ge(MemberQualificationDO::getExpireTime, start).lt(MemberQualificationDO::getExpireTime, end))) {
            result.add(new ExpiryReminder("QUALIFICATION", new co.yixiang.yshop.module.member.service.benefit.dto.MemberGiftExpiryReminderDTO(
                    q.getId(), q.getId(), BigDecimal.ZERO, BigDecimal.ZERO, q.getLevelName() + "会员资格", q.getExpireTime(), java.time.temporal.ChronoUnit.DAYS.between(now.toLocalDate(), q.getExpireTime().toLocalDate()))));
        }
        for (var g : drinks.selectList(new LambdaQueryWrapper<MemberDrinkGrantDO>().gt(MemberDrinkGrantDO::getRemaining, 0).ge(MemberDrinkGrantDO::getExpireTime, start).lt(MemberDrinkGrantDO::getExpireTime, end))) {
            result.add(new ExpiryReminder("DRINK", new co.yixiang.yshop.module.member.service.benefit.dto.MemberGiftExpiryReminderDTO(
                    g.getId(), g.getMemberId(), BigDecimal.ZERO, BigDecimal.ZERO, g.getName() + "剩余" + g.getRemaining() + "杯", g.getExpireTime(), java.time.temporal.ChronoUnit.DAYS.between(now.toLocalDate(), g.getExpireTime().toLocalDate()))));
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long submit(MemberOperationReqVO req, Long operatorId) {
        return submit(req, operatorId, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long submitIndependent(MemberOperationReqVO req, Long operatorId) {
        if (!req.getTags().isEmpty() || !req.getPublicTags().isEmpty()) throw fail("请通过独立标签入口维护会员标签");
        return submit(req, operatorId, true);
    }

    private Long submit(MemberOperationReqVO req, Long operatorId, boolean independentTags) {
        var member = points.lockMember(req.getMemberId());
        String payload = encode(req);
        var old = operations.selectOne(new LambdaQueryWrapper<MemberOperationDO>()
                .eq(MemberOperationDO::getRequestId, req.getRequestId()).last("FOR UPDATE"));
        if (old != null) {
            if (!req.getMemberId().equals(old.getMemberId()) || !sameRequest(payload, old.getPayload())) throw fail("请求编号已用于其他会员操作");
            return old.getId();
        }
        if (!independentTags) {
            var currentTags = tags.selectListByMemberId(member.getId());
            var internal = currentTags.stream().filter(t -> !Boolean.TRUE.equals(t.getCustomerVisible())).map(MemberTagDO::getTag).collect(Collectors.toSet());
            var visible = currentTags.stream().filter(t -> Boolean.TRUE.equals(t.getCustomerVisible())).map(MemberTagDO::getTag).collect(Collectors.toSet());
            if (!internal.equals(new HashSet<>(req.getTags())) || !visible.equals(new HashSet<>(req.getPublicTags())))
                throw fail("标签已独立管理，请刷新页面；原请求未执行，请核对后重新提交");
        }
        var qualification = qualifications.selectById(member.getId());
        int version = qualification == null ? 0 : qualification.getVersion();
        if (version != req.getVersion()) throw fail("会员资料已变化，请刷新后核对");
        if (req.getPaidAmount().signum() > 0 && (!Boolean.TRUE.equals(req.getReceiptConfirmed()) || req.getReceipt() == null || req.getReceipt().isBlank())) throw fail("请核对商户到账并填写收款凭证引用");
        if ("GIFT".equals(req.getAction()) && req.getPaidAmount().signum() != 0) throw fail("赠送操作不登记会员收款");
        if (req.getGiftAmount().signum() > 0 && (req.getGiftExpireTime() == null || !req.getGiftExpireTime().isAfter(LocalDateTime.now()))) throw fail("赠送额度有效期必须晚于当前时间");
        MemberBenefitConfigDO drinkConfig = null;
        if (req.getDrinkQuantity() > 0) {
            drinkConfig = configs.selectById(req.getDrinkConfigId());
            if (drinkConfig == null || !Integer.valueOf(2).equals(drinkConfig.getBenefitType()) || !Integer.valueOf(1).equals(drinkConfig.getStatus())
                    || drinkConfig.getDrinkProductId() == null || req.getDrinkExpireTime() == null || !req.getDrinkExpireTime().isAfter(LocalDateTime.now())) throw fail("请选择启用的赠饮及未来有效期");
        }
        var operation = new MemberOperationDO();
        operation.setRequestId(req.getRequestId()); operation.setMemberId(member.getId()); operation.setAction(req.getAction());
        operation.setPayload(payload); operation.setBeforePayload(encode(snapshot(member, qualification, tags.selectListByMemberId(member.getId()))));
        operation.setOperatorId(operatorId); operation.setCreateTime(LocalDateTime.now()); operations.insert(operation);
        if (!"GIFT".equals(req.getAction()) && req.getPaidAmount().signum() > 0) {
            var owner = customerOwner.findOwner(member.getId());
            savePerformance(operation, owner == null ? null : owner.shopId(), owner == null ? null : owner.employeeId(), owner == null ? null : owner.employeeName(), req.getPaidAmount(), operation.getId());
        }
        boolean insert = qualification == null;
        if (insert) { qualification = new MemberQualificationDO(); qualification.setId(member.getId()); qualification.setDiscount(BigDecimal.ONE); qualification.setLevelName("普通会员"); }
        if (!"GIFT".equals(req.getAction())) {
            var level = req.getLevelId() == null ? null : levels.selectById(req.getLevelId());
            if (level == null || req.getDiscount() == null) throw fail("请选择等级和授予折扣");
            if (req.getDiscount().signum() <= 0 || req.getDiscount().compareTo(BigDecimal.ONE) > 0) throw fail("折扣系数须大于零且不超过一");
            if (!Boolean.TRUE.equals(req.getPermanent()) && (req.getExpireTime() == null || !req.getExpireTime().isAfter(LocalDateTime.now()))) throw fail("请选择未来有效期或长期有效");
            if ("RENEW".equals(req.getAction()) && (qualification.getLevelId() == null || !qualification.getLevelId().equals(req.getLevelId())
                    || qualification.getExpireTime() == null || !Boolean.TRUE.equals(req.getPermanent()) && !req.getExpireTime().isAfter(qualification.getExpireTime()))) throw fail("续费应延长同等级有限期资格；其他变更请选择调整");
            qualification.setLevelId(level.getId()); qualification.setLevelName(level.getName()); qualification.setDiscount(req.getDiscount());
            qualification.setExpireTime(Boolean.TRUE.equals(req.getPermanent()) ? null : req.getExpireTime()); qualification.setOperationId(operation.getId());
            users.updateLevelId(member.getId(), level.getId());
        }
        qualification.setVersion(version + 1);
        if (insert) qualifications.insert(qualification); else qualifications.updateById(qualification);
        if (req.getGiftAmount().signum() > 0) {
            var gift = new MemberGiftCreateReqVO(); gift.setRequestId("member_" + req.getRequestId()); gift.setMemberId(member.getId()); gift.setSource(2);
            gift.setAmount(req.getGiftAmount()); gift.setExpireTime(req.getGiftExpireTime()); gift.setReason("会员操作#" + operation.getId() + "：" + req.getReason().substring(0, Math.min(160, req.getReason().length())));
            gifts.createGift(gift);
        }
        if (req.getPoints() > 0) points.grant(member.getId(), req.getPoints(), "member_" + req.getRequestId(), req.getReason(), operation.getId(), operatorId, req.getPointsExpireTime());
        if (drinkConfig != null) {
            var grant = new MemberDrinkGrantDO(); grant.setMemberId(member.getId()); grant.setConfigId(drinkConfig.getId());
            grant.setProductId(drinkConfig.getDrinkProductId()); grant.setName(drinkConfig.getName());
            grant.setQuantity(req.getDrinkQuantity()); grant.setRemaining(req.getDrinkQuantity()); grant.setExpireTime(req.getDrinkExpireTime()); grant.setOperationId(operation.getId()); drinks.insert(grant);
        }
        return operation.getId();
    }

    private void savePerformance(MemberOperationDO operation, Long shop, Long employee, String employeeName, BigDecimal amount, Long sourceId) {
        var row = new MemberPerformanceDO(); row.setOperationId(operation.getId()); row.setSourceOperationId(sourceId);
        row.setMemberId(operation.getMemberId()); row.setShopId(shop); row.setEmployeeId(employee); row.setEmployeeName(employeeName); row.setAmount(amount);
        row.setCreateTime(operation.getCreateTime()); row.setBusinessDate(performanceBusinessDate(operation.getCreateTime()));
        performance.insert(row);
    }

    static java.time.LocalDate performanceBusinessDate(LocalDateTime time) { return time.minusHours(6).toLocalDate(); }

    public Map<String, Object> get(Long memberId, boolean customer) {
        var member = users.selectById(memberId);
        if (member == null) throw fail("会员不存在");
        var result = snapshot(member, qualifications.selectById(memberId), tags.selectListByMemberId(memberId));
        if (customer) {
            result.put("tags", result.get("publicTags"));
            result.remove("internalTags");
        }
        result.put("drinks", drinks.selectList(new LambdaQueryWrapper<MemberDrinkGrantDO>().eq(MemberDrinkGrantDO::getMemberId, memberId)
                .gt(MemberDrinkGrantDO::getRemaining, 0).gt(MemberDrinkGrantDO::getExpireTime, LocalDateTime.now()).orderByAsc(MemberDrinkGrantDO::getExpireTime)));
        return result;
    }

    public PageResult<Map<String, Object>> page(UserPageReqVO page, Long levelId, String tag, Boolean expiring) {
        var query = new co.yixiang.yshop.framework.mybatis.core.query.LambdaQueryWrapperX<MemberUserDO>()
                .likeIfPresent(MemberUserDO::getNickname, page.getNickname()).likeIfPresent(MemberUserDO::getMobile, page.getPhone())
                .betweenIfPresent(MemberUserDO::getCreateTime, page.getCreateTime()).orderByDesc(MemberUserDO::getId);
        if (levelId != null || Boolean.TRUE.equals(expiring)) {
            var q = new LambdaQueryWrapper<MemberQualificationDO>().eq(levelId != null, MemberQualificationDO::getLevelId, levelId)
                    .and(w -> w.isNull(MemberQualificationDO::getExpireTime).or().gt(MemberQualificationDO::getExpireTime, LocalDateTime.now()));
            if (Boolean.TRUE.equals(expiring)) q.isNotNull(MemberQualificationDO::getExpireTime).le(MemberQualificationDO::getExpireTime, LocalDateTime.now().plusDays(7));
            var ids = qualifications.selectList(q).stream().map(MemberQualificationDO::getId).toList();
            if (ids.isEmpty()) return new PageResult<>(List.of(), 0L);
            query.in(MemberUserDO::getId, ids);
        }
        if (tag != null && !tag.isBlank()) {
            var ids = tags.selectList(new LambdaQueryWrapper<MemberTagDO>().like(MemberTagDO::getTag, tag.trim())).stream().map(MemberTagDO::getMemberId).toList();
            if (ids.isEmpty()) return new PageResult<>(List.of(), 0L);
            query.in(MemberUserDO::getId, ids);
        }
        var members = users.selectPage(page, query);
        if (members.getList().isEmpty()) return new PageResult<>(List.of(), members.getTotal());
        var ids = members.getList().stream().map(MemberUserDO::getId).toList();
        var qualificationMap = qualifications.selectBatchIds(ids).stream().collect(Collectors.toMap(MemberQualificationDO::getId, q -> q));
        var tagMap = tags.selectList(new LambdaQueryWrapper<MemberTagDO>().in(MemberTagDO::getMemberId, ids)).stream().collect(Collectors.groupingBy(MemberTagDO::getMemberId));
        return new PageResult<>(members.getList().stream().map(m -> snapshot(m, qualificationMap.get(m.getId()), tagMap.getOrDefault(m.getId(), List.of()))).toList(), members.getTotal());
    }

    private Map<String, Object> snapshot(MemberUserDO member, MemberQualificationDO qualification, List<MemberTagDO> memberTags) {
        boolean active = qualification != null && (qualification.getExpireTime() == null || qualification.getExpireTime().isAfter(LocalDateTime.now()));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", member.getId()); result.put("memberId", member.getId()); result.put("nickname", member.getNickname()); result.put("avatar", member.getAvatar());
        result.put("mobile", member.getMobile()); result.put("memberCode", member.getMemberCode()); result.put("createTime", member.getCreateTime()); result.put("loginType", member.getLoginType());
        result.put("levelId", active ? qualification.getLevelId() : null); result.put("levelName", active ? qualification.getLevelName() : "普通会员");
        result.put("discount", active ? qualification.getDiscount() : BigDecimal.ONE); result.put("expireTime", qualification == null ? null : qualification.getExpireTime());
        var pointOverview = points.overview(member);
        result.put("version", qualification == null ? 0 : qualification.getVersion()); result.put("points", pointOverview.available());
        result.put("pendingPoints", pointOverview.pending());
        result.put("giftRemain", giftMapper.selectActiveByMemberId(member.getId()).stream()
                .map(MemberGiftDO::getRemainAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        result.put("operationId", qualification == null ? null : qualification.getOperationId());
        result.put("tags", memberTags.stream().map(MemberTagDO::getTag).toList());
        result.put("internalTags", memberTags.stream().filter(t -> !Boolean.TRUE.equals(t.getCustomerVisible())).map(MemberTagDO::getTag).toList());
        result.put("publicTags", memberTags.stream().filter(t -> Boolean.TRUE.equals(t.getCustomerVisible())).map(MemberTagDO::getTag).toList());
        return result;
    }

    private String encode(Object value) { try { return json.writeValueAsString(value); } catch (Exception ex) { throw fail("会员操作记录保存失败"); } }
    private boolean sameRequest(String current, String previous) {
        try {
            // 老请求未携带积分期限；补齐空字段后比较，允许升级前的原请求核对结果。
            return current.equals(encode(json.readValue(previous, MemberOperationReqVO.class)));
        } catch (Exception ex) { throw fail("历史会员操作无法核对，请联系管理员"); }
    }
    private ServiceException fail(String message) { return new ServiceException(409, message); }
}

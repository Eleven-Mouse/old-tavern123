package co.yixiang.yshop.module.order.service.attribution;

import co.yixiang.yshop.framework.common.enums.UserTypeEnum;
import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.module.member.api.user.MemberUserApi;
import co.yixiang.yshop.module.member.api.benefit.MemberPointApi;
import co.yixiang.yshop.module.order.dal.dataobject.attribution.*;
import co.yixiang.yshop.module.order.dal.mysql.attribution.*;
import co.yixiang.yshop.module.order.dal.mysql.storeorder.StoreOrderMapper;
import co.yixiang.yshop.module.order.service.accounting.StaffShopScope;
import co.yixiang.yshop.module.store.api.setting.BusinessDayRule;
import co.yixiang.yshop.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class CustomerAttributionService {
    private final CustomerInvitationMapper invitations;
    private final CustomerAttributionMapper owners;
    private final CustomerOrderAttributionMapper facts;
    private final CustomerAttributionQueryMapper queries;
    private final StoreOrderMapper orders;
    private final MemberUserApi members;
    private final MemberPointApi memberPoints;
    private final AdminUserApi employees;
    private final StaffShopScope staffScope;
    private static final BusinessDayRule RULE = new BusinessDayRule("06:00");
    private static final SecureRandom RANDOM = new SecureRandom();

    public record Invitation(String token, @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer.class) LocalDateTime expiresAt) {}
    public record OwnerView(boolean bound, String employeeName,
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") LocalDate businessDate) {}
    public record InvitationPreview(String employeeName,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") @com.fasterxml.jackson.databind.annotation.JsonSerialize(using = com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer.class) LocalDateTime expiresAt) {}

    public Invitation issue(Long requestedShop) {
        Long shop = staffScope.resolve(requestedShop);
        Long employee = SecurityFrameworkUtils.getLoginUserId(); employees.validateUser(employee);
        byte[] random = new byte[15]; RANDOM.nextBytes(random);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        var row = new CustomerInvitationDO(); row.setShopId(shop); row.setEmployeeId(employee);
        row.setTokenHash(hash(token)); row.setExpiresAt(LocalDateTime.now().plusMinutes(10));
        invitations.insert(row);
        return new Invitation(token, row.getExpiresAt());
    }

    @Transactional(readOnly = true)
    public void validateIssuedToken(String token) {
        var row = invitations.selectOne(CustomerInvitationDO::getTokenHash, hash(token));
        if (row == null || !row.getEmployeeId().equals(SecurityFrameworkUtils.getLoginUserId())
                || row.getUsedBy() != null || !row.getExpiresAt().isAfter(LocalDateTime.now()))
            throw new ServiceException(400, "引导码已失效，请重新生成");
        staffScope.resolve(row.getShopId());
    }

    @Transactional(readOnly = true)
    public InvitationPreview preview(String token) {
        memberIdentity();
        var row = invitations.selectOne(CustomerInvitationDO::getTokenHash, hash(token));
        if (row == null || row.getUsedBy() != null || !row.getExpiresAt().isAfter(LocalDateTime.now()))
            throw new ServiceException(400, "引导码已失效，请向员工重新获取");
        var employee = employees.getUser(row.getEmployeeId());
        if (employee == null || !Integer.valueOf(0).equals(employee.getStatus())) throw new ServiceException(400, "员工引导码不可用");
        return new InvitationPreview(employee.getNickname(), row.getExpiresAt());
    }

    public OwnerView bind(String token) {
        Long member = memberIdentity();
        var invite = invitations.selectOne(new LambdaQueryWrapper<CustomerInvitationDO>()
                .eq(CustomerInvitationDO::getTokenHash, hash(token)).last("FOR UPDATE"));
        if (invite == null) throw new ServiceException(400, "引导码无效，请向员工重新获取");
        memberPoints.lockAccount(member);
        var owner = owners.selectOne(new LambdaQueryWrapper<CustomerAttributionDO>()
                .eq(CustomerAttributionDO::getMemberId, member).last("FOR UPDATE"));
        if (owner != null) {
            if (!owner.getEmployeeId().equals(invite.getEmployeeId()))
                throw new ServiceException(409, "已归属原服务员工，不可更换");
            return view(owner);
        }
        if (invite.getUsedBy() != null || !invite.getExpiresAt().isAfter(LocalDateTime.now()))
            throw new ServiceException(400, "引导码已失效，请向员工重新获取");
        var user = members.getUser(member);
        if (user == null || !Integer.valueOf(0).equals(user.getStatus())) throw new ServiceException(403, "会员身份不可用");
        employees.validateUser(invite.getEmployeeId());
        if (queries.historicalPayments(member) > 0)
            throw new ServiceException(409, "历史存在付款消费或金额待核对，不能作为新客首次绑定");
        owner = new CustomerAttributionDO(); owner.setShopId(invite.getShopId()); owner.setEmployeeId(invite.getEmployeeId());
        owner.setMemberId(member); owner.setInvitationId(invite.getId()); owner.setBoundTime(LocalDateTime.now());
        owner.setBusinessDate(RULE.dateOf(owner.getBoundTime()));
        try { owners.insert(owner); }
        catch (DuplicateKeyException conflict) { throw new ServiceException(409, "归属已被确认，请刷新查看，不能覆盖原归属"); }
        invite.setUsedBy(member); invitations.updateById(invite);
        return view(owner);
    }

    @Transactional(readOnly = true)
    public OwnerView mine() { return view(owners.selectOne(CustomerAttributionDO::getMemberId, memberIdentity())); }

    /** 仅由新订单同步保存链路调用，不查询回填历史订单。 */
    public void captureOrder(Long orderId) {
        if (facts.selectOne(CustomerOrderAttributionDO::getOrderId, orderId) != null) return;
        var order = orders.selectById(orderId);
        if (order == null || !Integer.valueOf(1).equals(order.getDineType()) || order.getUid() == null || order.getUid() <= 0) return;
        var owner = owners.selectOne(CustomerAttributionDO::getMemberId, order.getUid());
        if (owner == null) return;
        var fact = new CustomerOrderAttributionDO(); fact.setOrderId(orderId); fact.setAttributionId(owner.getId());
        fact.setEmployeeId(owner.getEmployeeId()); fact.setMemberId(owner.getMemberId());
        fact.setBusinessDate(RULE.dateOf(order.getCreateTime())); facts.insert(fact);
    }

    public void captureBatch(co.yixiang.yshop.module.order.dal.dataobject.storeorder.DineOrderBatchDO batch) {
        batch.setBusinessDate(RULE.dateOf(batch.getCreateTime()));
        if (batch.getMemberId() == null || batch.getMemberId() <= 0) return;
        var owner = owners.selectOne(CustomerAttributionDO::getMemberId, batch.getMemberId());
        if (owner != null) { batch.setAttributionId(owner.getId()); batch.setAttributionEmployeeId(owner.getEmployeeId()); }
    }

    public void copyForSplit(Long sourceOrder, Long targetOrder) {
        var source = facts.selectOne(CustomerOrderAttributionDO::getOrderId, sourceOrder);
        if (source == null) return;
        var fact = new CustomerOrderAttributionDO(); fact.setOrderId(targetOrder); fact.setAttributionId(source.getAttributionId());
        fact.setMemberId(source.getMemberId()); fact.setEmployeeId(source.getEmployeeId()); fact.setBusinessDate(source.getBusinessDate()); facts.insert(fact);
    }

    private OwnerView view(CustomerAttributionDO owner) {
        if (owner == null) return new OwnerView(false, null, null);
        var employee = employees.getUser(owner.getEmployeeId());
        return new OwnerView(true, employee == null ? "原服务员工" : employee.getNickname(), owner.getBusinessDate());
    }
    private Long memberIdentity() {
        var user = SecurityFrameworkUtils.getLoginUser();
        if (user == null || !UserTypeEnum.MEMBER.getValue().equals(user.getUserType())) throw new ServiceException(403, "请由顾客本人登录确认");
        return user.getId();
    }
    private String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}

package co.yixiang.yshop.module.member.service.bottle;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.member.dal.dataobject.bottle.*;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.bottle.*;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.infra.api.file.ProductThumbnailApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;

@Service
public class BottleStorageService {
    @Resource private BottleStorageMapper storage;
    @Resource private BottleWithdrawalMapper withdrawals;
    @Resource private MemberUserMapper members;
    @Resource private ProductThumbnailApi thumbnails;
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(java.time.format.ResolverStyle.STRICT);

    public record Member(Long id, String nickname, String avatar, String memberCode, String mobile) {}
    public record Item(Long id, String name, String specification, Integer initialQuantity,
                       Integer remainingQuantity, LocalDateTime expireTime, boolean expired) {}
    public record AdminItem(Long id, String name, String specification, String photo, Integer initialQuantity,
                            Integer remainingQuantity, LocalDateTime expireTime, boolean expired, String remark,
                            Long operatorId, LocalDateTime createTime) {}
    public record Create(@NotNull @Positive Long memberId, @NotBlank @Size(max=100) String name,
                         @NotBlank @Size(max=100) String specification, @NotBlank @Size(max=512) String photo,
                         @NotNull @Positive Integer quantity, @NotBlank String expireTime,
                         @NotBlank @Size(max=500) String remark,
                         @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,64}") String requestId) {}
    public record Withdraw(@NotNull @Positive Long memberId, @NotNull @Positive Long storageId,
                           @NotNull @Positive Integer quantity,
                           @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,64}") String requestId) {}

    public List<Member> search(String keyword) {
        if (keyword == null || !keyword.trim().matches("[A-Za-z0-9]{1,32}")) throw fail("请输入会员编号");
        String text = keyword.trim();
        return members.selectList(new LambdaQueryWrapper<MemberUserDO>().like(MemberUserDO::getMemberCode, text)
                .orderByAsc(MemberUserDO::getId).last("LIMIT 20")).stream()
                .map(m -> new Member(m.getId(), m.getNickname(), m.getAvatar(), m.getMemberCode(), m.getMobile())).toList();
    }

    public PageResult<Item> list(Long memberId, PageParam page) {
        PageResult<BottleStorageDO> result = storage.selectPage(page, new LambdaQueryWrapper<BottleStorageDO>()
                .eq(BottleStorageDO::getMemberId, memberId).orderByDesc(BottleStorageDO::getId));
        LocalDateTime now = LocalDateTime.now();
        return new PageResult<>(result.getList().stream().map(x -> new Item(x.getId(), x.getName(), x.getSpecification(),
                x.getInitialQuantity(), x.getRemainingQuantity(), x.getExpireTime(), isExpired(x.getExpireTime(), now))).toList(), result.getTotal());
    }

    public PageResult<AdminItem> adminList(Long memberId, PageParam page) {
        PageResult<BottleStorageDO> result = storage.selectPage(page, new LambdaQueryWrapper<BottleStorageDO>()
                .eq(BottleStorageDO::getMemberId, memberId).orderByDesc(BottleStorageDO::getId));
        LocalDateTime now = LocalDateTime.now();
        return new PageResult<>(result.getList().stream().map(x -> new AdminItem(x.getId(), x.getName(), x.getSpecification(),
                x.getPhoto(), x.getInitialQuantity(), x.getRemainingQuantity(), x.getExpireTime(), isExpired(x.getExpireTime(), now),
                x.getRemark(), x.getOperatorId(), x.getCreateTime())).toList(), result.getTotal());
    }

    public PageResult<BottleWithdrawalDO> history(Long memberId, Long storageId, PageParam page) {
        BottleStorageDO item = storage.selectById(storageId);
        if (item == null || !Objects.equals(item.getMemberId(), memberId)) throw fail("存酒记录不存在或会员不匹配");
        return withdrawals.selectPage(page, new LambdaQueryWrapper<BottleWithdrawalDO>()
                .eq(BottleWithdrawalDO::getStorageId, storageId).eq(BottleWithdrawalDO::getMemberId, memberId)
                .orderByDesc(BottleWithdrawalDO::getId));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(Create req, Long operator) {
        LocalDateTime expiry;
        try { expiry = LocalDateTime.parse(req.expireTime(), HOUR); }
        catch (DateTimeParseException ex) { throw fail("到期时间格式应为 yyyy-MM-dd HH:00"); }
        if (expiry.getMinute() != 0) throw fail("到期时间必须是整点");
        BottleStorageDO previous = storage.selectOne(new LambdaQueryWrapper<BottleStorageDO>().eq(BottleStorageDO::getRequestId, req.requestId()));
        if (previous != null) {
            if (!Objects.equals(previous.getMemberId(), req.memberId()) || !Objects.equals(previous.getOperatorId(), operator)
                    || !Objects.equals(previous.getName(), req.name().trim()) || !Objects.equals(previous.getSpecification(), req.specification().trim())
                    || !Objects.equals(previous.getPhoto(), req.photo().trim()) || !Objects.equals(previous.getInitialQuantity(), req.quantity())
                    || !Objects.equals(previous.getExpireTime(), expiry) || !Objects.equals(previous.getRemark(), req.remark().trim())) throw fail("请求编号已用于其他登记");
            return previous.getId();
        }
        if (!expiry.isAfter(LocalDateTime.now())) throw fail("到期时间必须是未来的整点");
        if (members.selectById(req.memberId()) == null) throw fail("会员不存在");
        try {
            if (!thumbnails.prepare(req.photo().trim())) throw fail("照片无法读取，请上传 JPG 或 PNG 图片");
        } catch (java.io.IOException ex) { throw fail("照片处理失败，请重新上传"); }
        BottleStorageDO item = new BottleStorageDO();
        item.setMemberId(req.memberId()); item.setName(req.name().trim()); item.setSpecification(req.specification().trim());
        item.setPhoto(req.photo().trim()); item.setInitialQuantity(req.quantity()); item.setRemainingQuantity(req.quantity());
        item.setExpireTime(expiry); item.setRemark(req.remark().trim()); item.setOperatorId(operator);
        item.setCreateTime(LocalDateTime.now()); item.setRequestId(req.requestId()); storage.insert(item);
        return item.getId();
    }
    public byte[] photo(Long memberId, Long storageId) {
        BottleStorageDO item = storage.selectById(storageId);
        if (item == null || !Objects.equals(memberId, item.getMemberId())) return null;
        return thumbnails.get(item.getPhoto());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long withdraw(Withdraw req, Long operator) {
        BottleStorageDO item = storage.selectForUpdate(req.storageId());
        if (item == null || !Objects.equals(item.getMemberId(), req.memberId())) throw fail("存酒记录不存在或会员不匹配");
        BottleWithdrawalDO previous = withdrawals.selectOne(new LambdaQueryWrapper<BottleWithdrawalDO>().eq(BottleWithdrawalDO::getRequestId, req.requestId()));
        if (previous != null) {
            if (!Objects.equals(previous.getStorageId(), req.storageId()) || !Objects.equals(previous.getMemberId(), req.memberId())
                    || !Objects.equals(previous.getQuantity(), req.quantity()) || !Objects.equals(previous.getOperatorId(), operator)) throw fail("请求编号已用于其他取酒");
            return previous.getId();
        }
        if (isExpired(item.getExpireTime(), LocalDateTime.now())) throw fail("存酒已到期，请线下处理");
        if (req.quantity() > item.getRemainingQuantity()) throw fail("取出瓶数超过剩余瓶数");
        item.setRemainingQuantity(item.getRemainingQuantity() - req.quantity());
        storage.updateById(item);
        BottleWithdrawalDO log = new BottleWithdrawalDO();
        log.setStorageId(item.getId()); log.setMemberId(req.memberId()); log.setQuantity(req.quantity());
        log.setOperatorId(operator); log.setCreateTime(LocalDateTime.now()); log.setRequestId(req.requestId());
        withdrawals.insert(log);
        return log.getId();
    }
    static boolean isExpired(LocalDateTime expiry, LocalDateTime now) { return !expiry.isAfter(now); }
    private ServiceException fail(String message) { return new ServiceException(409, message); }
}

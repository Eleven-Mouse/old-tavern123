package co.yixiang.yshop.module.member.service.bottle;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.module.infra.api.file.BottlePhotoApi;
import co.yixiang.yshop.module.member.dal.dataobject.bottle.*;
import co.yixiang.yshop.module.member.dal.mysql.bottle.*;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.time.format.*;
import java.util.*;

@Service
public class BottlePhotosService {
    @Resource private BottleStorageMapper storage;
    @Resource private BottlePhotoMapper photos;
    @Resource private MemberUserMapper members;
    @Resource private BottlePhotoApi files;
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT);
    public record Create(@NotNull @Positive Long memberId, @NotBlank @Size(max=100) String name,
                         @NotBlank @Size(max=100) String specification,
                         @NotEmpty List<@NotBlank @Size(max=512) String> photos,
                         @NotNull @Positive Integer quantity, @NotBlank String expireTime,
                         @NotBlank @Size(max=500) String remark,
                         @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,64}") String requestId) {}
    public record Photo(Long id, String url) {}

    private List<BottlePhotoDO> rows(Long storageId) {
        return photos.selectList(new LambdaQueryWrapper<BottlePhotoDO>().eq(BottlePhotoDO::getStorageId, storageId).orderByAsc(BottlePhotoDO::getPosition));
    }
    private BottleStorageDO own(Long memberId, Long storageId) {
        BottleStorageDO item = storage.selectById(storageId);
        if (item == null || !Objects.equals(item.getMemberId(), memberId)) throw fail("存酒记录不存在或会员不匹配");
        return item;
    }
    public List<Photo> adminPhotos(Long memberId, Long storageId) {
        var item = own(memberId, storageId); var rows = rows(storageId);
        if (rows.isEmpty()) return List.of(new Photo(0L, item.getPhoto()));
        return rows.stream().map(p -> new Photo(p.getId(), p.getPhoto())).toList();
    }
    public List<Long> customerPhotoIds(Long memberId, Long storageId) {
        own(memberId, storageId); var rows = rows(storageId);
        return rows.isEmpty() ? List.of(0L) : rows.stream().map(BottlePhotoDO::getId).toList();
    }
    public byte[] customerPhoto(Long memberId, Long storageId, Long photoId) {
        var item = own(memberId, storageId);
        if (photoId == 0L && rows(storageId).isEmpty()) return files.thumbnail(item.getPhoto());
        BottlePhotoDO photo = photos.selectById(photoId);
        if (photo == null || !Objects.equals(photo.getStorageId(), storageId)) return null;
        return files.thumbnail(photo.getPhoto());
    }
    @Transactional(rollbackFor = Exception.class)
    public Long create(Create req, Long operator) {
        LocalDateTime expiry;
        try { expiry = LocalDateTime.parse(req.expireTime(), HOUR); }
        catch (DateTimeParseException ex) { throw fail("到期时间格式应为 yyyy-MM-dd HH:00"); }
        if (expiry.getMinute() != 0) throw fail("到期时间必须是整点");
        List<String> urls = req.photos().stream().map(String::trim).toList();
        BottleStorageDO previous = storage.selectOne(new LambdaQueryWrapper<BottleStorageDO>().eq(BottleStorageDO::getRequestId, req.requestId()));
        if (previous != null) {
            var existing = rows(previous.getId()).stream().map(BottlePhotoDO::getPhoto).toList();
            if (existing.isEmpty()) existing = List.of(previous.getPhoto());
            if (!Objects.equals(previous.getMemberId(), req.memberId()) || !Objects.equals(previous.getOperatorId(), operator)
                    || !Objects.equals(previous.getName(), req.name().trim()) || !Objects.equals(previous.getSpecification(), req.specification().trim())
                    || !Objects.equals(existing, urls) || !Objects.equals(previous.getInitialQuantity(), req.quantity())
                    || !Objects.equals(previous.getExpireTime(), expiry) || !Objects.equals(previous.getRemark(), req.remark().trim())) throw fail("请求编号已用于其他登记");
            return previous.getId();
        }
        if (!expiry.isAfter(LocalDateTime.now())) throw fail("到期时间必须是未来的整点");
        if (members.selectById(req.memberId()) == null) throw fail("会员不存在");
        for (String url : urls) if (files.thumbnail(url) == null) throw fail("照片无法处理，请使用小于 5MB 且不超过 2500 万像素的 JPEG 或 PNG 图片");
        BottleStorageDO item = new BottleStorageDO();
        item.setMemberId(req.memberId()); item.setName(req.name().trim()); item.setSpecification(req.specification().trim());
        item.setPhoto(urls.get(0)); item.setInitialQuantity(req.quantity()); item.setRemainingQuantity(req.quantity());
        item.setExpireTime(expiry); item.setRemark(req.remark().trim()); item.setOperatorId(operator);
        item.setCreateTime(LocalDateTime.now()); item.setRequestId(req.requestId()); storage.insert(item);
        for (int i=0; i<urls.size(); i++) {
            BottlePhotoDO photo = new BottlePhotoDO(); photo.setStorageId(item.getId()); photo.setPosition(i); photo.setPhoto(urls.get(i)); photos.insert(photo);
        }
        return item.getId();
    }
    private ServiceException fail(String message) { return new ServiceException(409, message); }
}

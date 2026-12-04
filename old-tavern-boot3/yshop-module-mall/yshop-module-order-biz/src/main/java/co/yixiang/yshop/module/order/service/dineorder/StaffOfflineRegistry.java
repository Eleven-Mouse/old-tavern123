package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.Objects;

@Service @RequiredArgsConstructor
public class StaffOfflineRegistry {
    private final StaffOfflineRequestMapper mapper;
    /** 即使后续业务回滚，也保留首次请求摘要，禁止原编号换参数。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void remember(String id, Long staff, String digest) {
        mapper.reserve(id, staff);
        var row = mapper.lock(id);
        if (!Objects.equals(row.getStaffId(), staff) || row.getDigest() != null && !row.getDigest().equals(digest))
            throw new ServiceException(409, "原请求编号已绑定其他内容，请核对原结果");
        if (row.getDigest() == null) mapper.fingerprint(id, digest);
    }
}

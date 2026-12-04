package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberGiftCreateReqVO;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberGiftPageReqVO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberTagDO;
import co.yixiang.yshop.module.member.controller.admin.benefit.vo.MemberTagSetReqVO;
import co.yixiang.yshop.module.member.service.benefit.dto.MemberGiftExpiryReminderDTO;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import java.util.List;
import java.time.LocalDateTime;

public interface MemberGiftService {
    Long createGift(MemberGiftCreateReqVO reqVO);
    PageResult<MemberGiftDO> getGiftPage(MemberGiftPageReqVO reqVO);
    List<MemberTagDO> getTags(Long memberId);
    void setTags(MemberTagSetReqVO reqVO);
    List<MemberGiftDO> getExpiringGifts(LocalDateTime start, LocalDateTime end);
    int expireDueGifts();
    int markExpiringGifts();
    List<MemberGiftExpiryReminderDTO> getExpiryReminders(@Min(0) @Max(7) Integer days);
}

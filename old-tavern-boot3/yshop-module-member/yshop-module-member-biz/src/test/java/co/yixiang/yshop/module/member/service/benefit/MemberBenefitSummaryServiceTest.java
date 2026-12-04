package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitConfigDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberLevelDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberTagDO;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitConfigMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberLevelMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberTagMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.member.service.benefit.dto.MemberBenefitSummaryDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberBenefitSummaryServiceTest {
    @InjectMocks private MemberBenefitSummaryService service;
    @Mock private MemberUserMapper memberUserMapper;
    @Mock private MemberLevelMapper memberLevelMapper;
    @Mock private co.yixiang.yshop.module.member.dal.mysql.operation.MemberQualificationMapper qualifications;
    @Mock private MemberGiftMapper memberGiftMapper;
    @Mock private MemberTagMapper memberTagMapper;
    @Mock private MemberBenefitConfigMapper memberBenefitConfigMapper;

    @Test
    void getSummary_shouldOnlyReturnEnabledBenefitsAndSevenDayGifts() {
        when(memberUserMapper.selectById(1L)).thenReturn(MemberUserDO.builder().id(1L).nickname("奶龙").memberCode("M0001").levelId(2L).build());
        when(memberLevelMapper.selectById(2L)).thenReturn(new MemberLevelDO().setName("VIP").setDiscount(new BigDecimal("0.88")));
        when(memberGiftMapper.selectActiveByMemberId(1L)).thenReturn(List.of(
                gift("10.00", LocalDateTime.now().plusDays(3)), gift("20.00", LocalDateTime.now().plusDays(8)).setSource(4).setReason("生日礼：生日赠礼"), gift("5.00", null)));
        when(memberTagMapper.selectListByMemberId(1L)).thenReturn(List.of(new MemberTagDO().setTag("爱特调")));
        when(memberBenefitConfigMapper.selectList()).thenReturn(List.of(
                benefit(1, 1, "折扣"), benefit(2, 0, "停用赠饮")));

        MemberBenefitSummaryDTO result = service.getSummary(1L);

        assertEquals("VIP", result.getLevelName());
        assertEquals(new BigDecimal("0.88"), result.getDiscount());
        assertEquals(new BigDecimal("35.00"), result.getGiftRemain());
        assertEquals(1, result.getExpiringGifts().size());
        assertEquals(1, result.getBirthdayGifts().size());
        assertEquals("生日礼：生日赠礼", result.getBirthdayGifts().get(0).getReason());
        assertEquals(List.of("爱特调"), result.getTags());
        assertEquals(1, result.getBenefits().size());
        assertTrue(result.getBenefits().stream().allMatch(item -> !"停用赠饮".equals(item.getName())));
    }

    private static MemberGiftDO gift(String amount, LocalDateTime expireTime) {
        return new MemberGiftDO().setRemainAmount(new BigDecimal(amount)).setExpireTime(expireTime);
    }

    private static MemberBenefitConfigDO benefit(int sort, int status, String name) {
        return new MemberBenefitConfigDO().setSort(sort).setStatus(status).setName(name).setBenefitType(1).setContent(name);
    }
}

package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitConfigDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberGiftDO;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitLogDO;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitConfigMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitLogMapper;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberGiftMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberBirthdayGiftServiceTest {
    @InjectMocks private MemberBirthdayGiftService service;
    @Mock private MemberBenefitConfigMapper memberBenefitConfigMapper;
    @Mock private MemberGiftMapper memberGiftMapper;
    @Mock private MemberBenefitLogMapper memberBenefitLogMapper;
    @Mock private MemberUserMapper memberUserMapper;

    @Test
    void grantToday_shouldCreateOneExpiringGiftForBirthdayMember() {
        MemberBenefitConfigDO config = new MemberBenefitConfigDO();
        config.setId(8L); config.setBenefitType(3); config.setStatus(1); config.setName("生日赠礼");
        config.setBirthdayGiftAmount(new BigDecimal("18.80")); config.setBirthdayValidDays(30);
        when(memberBenefitConfigMapper.selectList()).thenReturn(List.of(config));
        when(memberUserMapper.selectBirthdayMembers(any(LocalDate.class))).thenReturn(List.of(new MemberUserDO().setId(6L)));

        assertEquals(1, service.grantToday());

        ArgumentCaptor<MemberGiftDO> gift = ArgumentCaptor.forClass(MemberGiftDO.class);
        verify(memberGiftMapper).insert(gift.capture());
        assertEquals(4, gift.getValue().getSource());
        assertEquals(8L, gift.getValue().getBenefitConfigId());
        assertEquals(new BigDecimal("18.80"), gift.getValue().getRemainAmount());
        verify(memberUserMapper).incGiftRemain(6L, new BigDecimal("18.80"));
        ArgumentCaptor<MemberBenefitLogDO> log = ArgumentCaptor.forClass(MemberBenefitLogDO.class);
        verify(memberBenefitLogMapper).insert(log.capture());
        assertEquals(3, log.getValue().getBenefitType());
        assertEquals("18.80", log.getValue().getValue());
    }

    @Test
    void grantToday_shouldSkipExistingBirthdayGiftWithoutDuplicateLog() {
        MemberBenefitConfigDO config = new MemberBenefitConfigDO();
        config.setId(8L); config.setBenefitType(3); config.setStatus(1); config.setName("生日赠礼");
        config.setBirthdayGiftAmount(new BigDecimal("18.80")); config.setBirthdayValidDays(30);
        when(memberBenefitConfigMapper.selectList()).thenReturn(List.of(config));
        when(memberUserMapper.selectBirthdayMembers(any(LocalDate.class))).thenReturn(List.of(new MemberUserDO().setId(6L)));
        when(memberGiftMapper.selectAutoGift(eq(6L), eq(8L), any(LocalDate.class))).thenReturn(new MemberGiftDO());

        assertEquals(0, service.grantToday());

        verify(memberGiftMapper, never()).insert(any(MemberGiftDO.class));
        verify(memberBenefitLogMapper, never()).insert(any(MemberBenefitLogDO.class));
    }
}

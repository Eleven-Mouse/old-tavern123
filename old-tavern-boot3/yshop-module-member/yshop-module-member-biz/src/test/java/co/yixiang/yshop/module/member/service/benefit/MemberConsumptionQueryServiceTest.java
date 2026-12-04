package co.yixiang.yshop.module.member.service.benefit;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.common.pojo.PageParam;
import co.yixiang.yshop.framework.common.pojo.PageResult;
import co.yixiang.yshop.module.member.dal.dataobject.benefit.MemberBenefitLogDO;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.benefit.MemberBenefitLogMapper;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import co.yixiang.yshop.module.order.api.member.MemberConsumptionApi;
import co.yixiang.yshop.module.order.api.member.MemberConsumptionDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberConsumptionQueryServiceTest {
    @InjectMocks private MemberConsumptionQueryService service;
    @Mock private MemberConsumptionApi consumptionApi;
    @Mock private MemberBenefitLogMapper benefitLogMapper;
    @Mock private MemberUserMapper memberUserMapper;

    @Test
    void getPage_shouldJoinOnlyCurrentPagesMemberBenefitsInOneQuery() {
        var page = new PageParam();
        when(memberUserMapper.selectById(1L)).thenReturn(new MemberUserDO().setId(1L));
        when(consumptionApi.getPage(1L, page)).thenReturn(new PageResult<>(List.of(
                new MemberConsumptionDTO().setOrderId(11L), new MemberConsumptionDTO().setOrderId(12L)), 2L));
        when(benefitLogMapper.selectForOrders(1L, List.of(11L, 12L))).thenReturn(List.of(
                new MemberBenefitLogDO().setOrderId(11L).setBenefitType(2).setValue("特调").setRemark("内部备注")));

        var result = service.getPage(1L, page);

        assertEquals(2L, result.getTotal());
        assertEquals(List.of(new MemberConsumptionQueryService.BenefitUsage(2, "特调")), result.getList().get(0).benefits());
        assertTrue(result.getList().get(1).benefits().isEmpty());
        verify(benefitLogMapper).selectForOrders(1L, List.of(11L, 12L));
    }

    @Test
    void getPage_shouldKeepTotalWhenRequestedPageIsEmpty() {
        var page = new PageParam();
        when(memberUserMapper.selectById(1L)).thenReturn(new MemberUserDO().setId(1L));
        when(consumptionApi.getPage(1L, page)).thenReturn(new PageResult<>(List.of(), 3L));

        var result = service.getPage(1L, page);

        assertEquals(3L, result.getTotal());
        assertTrue(result.getList().isEmpty());
        verifyNoInteractions(benefitLogMapper);
    }

    @Test
    void getPage_shouldRejectAnonymousOrMissingMember() {
        assertThrows(ServiceException.class, () -> service.getPage(0L, new PageParam()));
        assertThrows(ServiceException.class, () -> service.getPage(1L, new PageParam()));
        verifyNoInteractions(consumptionApi, benefitLogMapper);
    }
}

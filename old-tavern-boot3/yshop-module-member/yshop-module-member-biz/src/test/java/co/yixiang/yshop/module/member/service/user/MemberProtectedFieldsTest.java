package co.yixiang.yshop.module.member.service.user;

import co.yixiang.yshop.module.member.controller.admin.user.vo.*;
import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberProtectedFieldsTest {
    @InjectMocks UserServiceImpl service;
    @Mock MemberUserMapper userMapper;
    MemberUserDO existing() { return new MemberUserDO().setId(1L).setIntegral(BigDecimal.TEN).setLevelId(2L).setMemberCode("M0000000001"); }
    @Test void ordinaryProfileCannotChangeLevelPointsOrMemberIdentity() {
        when(userMapper.selectById(1L)).thenReturn(existing());
        var req=new UserUpdateReqVO(); req.setId(1L); req.setLevelId(9L);
        assertThrows(RuntimeException.class,()->service.updateUser(req));
        req.setLevelId(2L); req.setIntegral(new BigDecimal("99"));
        assertThrows(RuntimeException.class,()->service.updateUser(req));
        req.setIntegral(BigDecimal.TEN); req.setMemberCode("other_member");
        assertThrows(RuntimeException.class,()->service.updateUser(req));
        verify(userMapper,never()).updateById(any(MemberUserDO.class));
    }
    @Test void unchangedProtectedFieldsAreNotWrittenBackByProfileUpdate() {
        when(userMapper.selectById(1L)).thenReturn(existing());
        var req=new UserUpdateReqVO(); req.setId(1L); req.setLevelId(2L); req.setIntegral(BigDecimal.TEN); req.setMemberCode("M0000000001"); req.setNickname("新昵称");
        service.updateUser(req);
        var capture=ArgumentCaptor.forClass(MemberUserDO.class); verify(userMapper).updateById(capture.capture());
        assertNull(capture.getValue().getIntegral()); assertNull(capture.getValue().getLevelId()); assertNull(capture.getValue().getMemberCode());
        assertEquals("新昵称",capture.getValue().getNickname());
    }
    @Test void profileCreationDoesNotAllowUntrackedPointsGrant() {
        var req=new UserCreateReqVO(); req.setIntegral(BigDecimal.ONE);
        assertThrows(RuntimeException.class,()->service.createUser(req)); verifyNoInteractions(userMapper);
    }
    @Test void manuallyCreatedMemberGetsServerGeneratedCodeAndEnabledStatus() {
        doAnswer(call -> { call.getArgument(0,MemberUserDO.class).setId(7L); return 1; }).when(userMapper).insert(any(MemberUserDO.class));
        when(userMapper.updateById(any(MemberUserDO.class))).thenReturn(1);
        var req=new UserCreateReqVO(); req.setNickname("会员"); req.setMemberCode("client_forged_code");
        assertEquals(7L,service.createUser(req));
        var created=ArgumentCaptor.forClass(MemberUserDO.class); verify(userMapper).insert(created.capture());
        assertEquals(0,created.getValue().getStatus()); assertEquals(BigDecimal.ZERO,created.getValue().getIntegral());
        var updated=ArgumentCaptor.forClass(MemberUserDO.class); verify(userMapper).updateById(updated.capture()); assertEquals("M0000000007",updated.getValue().getMemberCode());
    }
}

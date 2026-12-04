package co.yixiang.yshop.module.member.service.user;

import co.yixiang.yshop.module.member.dal.dataobject.user.MemberUserDO;
import co.yixiang.yshop.module.member.dal.mysql.user.MemberUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WechatMemberRegistrationTest {
    private final MemberUserServiceImpl service = new MemberUserServiceImpl();
    private final MemberUserMapper mapper = mock(MemberUserMapper.class);

    @BeforeEach
    void setUp() {
        var passwords = mock(PasswordEncoder.class);
        when(passwords.encode(anyString())).thenReturn("hashed-random-password");
        ReflectionTestUtils.setField(service, "memberUserMapper", mapper);
        ReflectionTestUtils.setField(service, "passwordEncoder", passwords);
    }

    @Test
    void newWechatIdentityGetsNoMobileAndReceivesMemberCode() {
        when(mapper.insert(any(MemberUserDO.class))).thenAnswer(call -> {
            ((MemberUserDO) call.getArgument(0)).setId(12L);
            return 1;
        });
        var user = service.createWechatUserIfAbsent("verified-openid", "127.0.0.1");
        assertNull(user.getMobile());
        assertEquals("verified-openid", user.getRoutineOpenid());
        assertEquals("M0000000012", user.getMemberCode());
        assertEquals(0, user.getStatus());
        assertEquals("hashed-random-password", user.getPassword());
        assertTrue(user.getUsername().startsWith("wx_"));
        assertFalse(user.getUsername().contains("verified-openid"));
        verify(mapper).updateById(user);
    }

    @Test
    void existingMemberIsReturnedWithoutChangingIdentityOrBenefits() {
        var existing = MemberUserDO.builder().id(12L).status(1).build();
        when(mapper.selectOne(any())).thenReturn(existing);
        assertSame(existing, service.createWechatUserIfAbsent("verified-openid", "127.0.0.1"));
        verify(mapper, never()).insert(any(MemberUserDO.class));
        verify(mapper, never()).updateById(any(MemberUserDO.class));
    }

    @Test
    void uniqueKeyLoserReturnsTheAlreadyCreatedMember() {
        var winner = MemberUserDO.builder().id(12L).routineOpenid("verified-openid").build();
        when(mapper.selectOne(any())).thenReturn(null, winner);
        when(mapper.insert(any(MemberUserDO.class))).thenThrow(new DuplicateKeyException("identity conflict"));
        assertSame(winner, service.createWechatUserIfAbsent("verified-openid", "127.0.0.1"));
        verify(mapper, never()).updateById(any(MemberUserDO.class));
    }

    @Test
    void unrelatedUniqueConflictIsNotTreatedAsSuccessfulRegistration() {
        when(mapper.insert(any(MemberUserDO.class))).thenThrow(new DuplicateKeyException("other conflict"));
        assertThrows(DuplicateKeyException.class, () -> service.createWechatUserIfAbsent("verified-openid", "127.0.0.1"));
        assertThrows(IllegalArgumentException.class, () -> service.createWechatUserIfAbsent(" ", "127.0.0.1"));
    }
}

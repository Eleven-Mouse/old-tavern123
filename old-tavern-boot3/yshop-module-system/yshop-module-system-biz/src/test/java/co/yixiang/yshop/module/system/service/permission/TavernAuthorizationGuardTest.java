package co.yixiang.yshop.module.system.service.permission;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.test.core.ut.BaseDbUnitTest;
import co.yixiang.yshop.module.system.dal.dataobject.permission.*;
import co.yixiang.yshop.module.system.dal.dataobject.user.AdminUserDO;
import co.yixiang.yshop.module.system.dal.mysql.permission.*;
import co.yixiang.yshop.module.system.dal.mysql.user.AdminUserMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static co.yixiang.yshop.framework.test.core.util.RandomUtils.randomPojo;

@Import(TavernAuthorizationGuard.class)
class TavernAuthorizationGuardTest extends BaseDbUnitTest {
    @Resource TavernAuthorizationGuard guard;
    @Resource RoleMapper roles;
    @Resource UserRoleMapper bindings;
    @Resource RoleMenuMapper grants;
    @Resource MenuMapper menus;
    @Resource AdminUserMapper users;
    @Resource javax.sql.DataSource dataSource;

    @BeforeEach void setup() {
        users.insert(randomPojo(AdminUserDO.class).setSex(1).setId(10L).setStatus(0));
        users.insert(randomPojo(AdminUserDO.class).setSex(1).setId(20L).setStatus(0));
        roles.insert(randomPojo(RoleDO.class).setType(2).setDataScope(1).setId(10L).setCode("tavern_admin").setStatus(0));
        roles.insert(randomPojo(RoleDO.class).setType(2).setDataScope(1).setId(20L).setCode("tavern_owner").setStatus(0));
        roles.insert(randomPojo(RoleDO.class).setType(2).setDataScope(1).setId(30L).setCode("custom").setStatus(0));
        bindings.insert(new UserRoleDO().setUserId(10L).setRoleId(10L));
        bindings.insert(new UserRoleDO().setUserId(20L).setRoleId(20L));
        menus.insert(randomPojo(MenuDO.class).setType(3).setParentId(0L).setId(100L).setStatus(0));
        menus.insert(randomPojo(MenuDO.class).setType(3).setParentId(0L).setId(200L).setStatus(0));
        grants.insert(new RoleMenuDO().setRoleId(10L).setMenuId(100L));
        login(10L);
    }

    private void login(Long id) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new LoginUser().setId(id).setUserType(2), "", AuthorityUtils.NO_AUTHORITIES));
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void administratorCannotGrantOwnerOrChangeOwnRoles() {
        assertThrows(ServiceException.class, () -> guard.assignRoles(20L, Set.of(10L)));
        assertThrows(ServiceException.class, () -> guard.assignRoles(10L, Set.of(20L)));
        assertThrows(ServiceException.class, () -> guard.createRole("tavern_owner"));
    }

    @Test void menuGrantMustStayWithinCurrentActorCeiling() {
        assertDoesNotThrow(() -> guard.assignMenus(30L, Set.of(100L)));
        assertThrows(ServiceException.class, () -> guard.assignMenus(30L, Set.of(200L)));
        assertThrows(ServiceException.class, () -> guard.assignMenus(30L, Set.of(999L)));
        assertThrows(ServiceException.class, () -> guard.assignMenus(10L, Set.of(100L)));
    }

    @Test void cannotAssignExistingRoleWithPrivilegesOutsideCeiling() {
        grants.insert(new RoleMenuDO().setRoleId(30L).setMenuId(200L));
        users.insert(randomPojo(AdminUserDO.class).setSex(1).setId(30L).setStatus(0));
        assertThrows(ServiceException.class, () -> guard.assignRoles(30L, Set.of(30L)));
    }

    @Test void ownerCannotRemoveLastHighestAccountOrDisableItsRole() {
        login(20L);
        assertThrows(ServiceException.class, () -> guard.changeUser(20L, true));
        assertThrows(ServiceException.class, () -> guard.assignRoles(20L, Set.of(30L)));
        assertThrows(ServiceException.class, () -> guard.changeRole(20L, "tavern_owner", false, true));
    }

    @Test void anotherEnabledHighestAccountAllowsRemovalButDisabledOneDoesNot() {
        login(20L);
        bindings.insert(new UserRoleDO().setUserId(10L).setRoleId(20L));
        assertDoesNotThrow(() -> guard.changeUser(20L, true));
        users.updateById(new AdminUserDO().setId(10L).setStatus(1));
        assertThrows(ServiceException.class, () -> guard.changeUser(20L, true));
    }

    @Test void concurrentRemovalOfTwoHighestAccountsLeavesOneEnabled() throws Exception {
        bindings.insert(new UserRoleDO().setUserId(10L).setRoleId(20L));
        var transactions = new org.springframework.transaction.support.TransactionTemplate(new org.springframework.jdbc.datasource.DataSourceTransactionManager(dataSource));
        var start = new java.util.concurrent.CountDownLatch(1);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var attempts = new java.util.ArrayList<java.util.concurrent.Future<Boolean>>();
            for (Long id : java.util.List.of(10L,20L)) {
                attempts.add(executor.submit(() -> {
                    login(id); start.await();
                    try {
                        return transactions.execute(status -> {
                            guard.lock(); guard.changeUser(id,true);
                            users.updateById(new AdminUserDO().setId(id).setStatus(1)); return true;
                        });
                    } catch (ServiceException expected) { return false; }
                    finally { SecurityContextHolder.clearContext(); }
                }));
            }
            start.countDown();
            int succeeded = 0;
            for (var attempt : attempts) if (attempt.get(15, java.util.concurrent.TimeUnit.SECONDS)) succeeded++;
            assertEquals(1,succeeded);
            assertEquals(1, users.selectList().stream().filter(user -> Integer.valueOf(0).equals(user.getStatus())).count());
        } finally { executor.shutdownNow(); }
    }

    @Test void usedRoleCannotBeDeletedAndReservedCodeCannotBeRenamed() {
        login(20L);
        assertThrows(ServiceException.class, () -> guard.changeRole(10L, null, true, false));
        assertThrows(ServiceException.class, () -> guard.changeRole(10L, "ordinary", false, false));
        assertDoesNotThrow(() -> guard.changeRole(30L, null, true, false));
    }
}

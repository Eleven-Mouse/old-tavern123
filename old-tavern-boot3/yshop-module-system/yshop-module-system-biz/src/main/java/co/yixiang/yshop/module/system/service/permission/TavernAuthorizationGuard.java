package co.yixiang.yshop.module.system.service.permission;

import co.yixiang.yshop.framework.common.exception.ServiceException;
import co.yixiang.yshop.framework.security.core.util.SecurityFrameworkUtils;
import co.yixiang.yshop.framework.datapermission.core.annotation.DataPermission;
import co.yixiang.yshop.module.system.dal.dataobject.permission.*;
import co.yixiang.yshop.module.system.dal.mysql.permission.*;
import co.yixiang.yshop.module.system.dal.mysql.user.AdminUserMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/** 授权写入使用数据库当前值，避免缓存或前端选项成为提权入口。 */
@Service
@DataPermission(enable = false)
public class TavernAuthorizationGuard {
    @Resource private RoleMapper roles;
    @Resource private UserRoleMapper userRoles;
    @Resource private RoleMenuMapper roleMenus;
    @Resource private MenuMapper menus;
    @Resource private AdminUserMapper users;

    public void lock() {
        // 所有管理权限写操作按相同顺序锁角色，串行核验最后管理者。
        roles.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<RoleDO>()
                .orderByAsc(RoleDO::getId).last("FOR UPDATE"));
        actor();
    }

    private Long actor() {
        var login = SecurityFrameworkUtils.getLoginUser();
        if (login == null || !Integer.valueOf(2).equals(login.getUserType())) deny("仅员工可管理权限");
        Long id = SecurityFrameworkUtils.getLoginUserId();
        var user = id == null ? null : users.selectById(id);
        if (user == null || !Integer.valueOf(0).equals(user.getStatus())) deny("操作账号已失效");
        return id;
    }

    private List<RoleDO> userRoles(Long id) {
        Set<Long> ids = userRoles.selectListByUserId(id).stream().map(UserRoleDO::getRoleId).collect(Collectors.toSet());
        return ids.isEmpty() ? List.of() : roles.selectBatchIds(ids);
    }

    private boolean highest(RoleDO role) {
        return "super_admin".equals(role.getCode()) || "tavern_owner".equals(role.getCode());
    }

    private boolean elevated() {
        return userRoles(actor()).stream().anyMatch(r -> highest(r) && Integer.valueOf(0).equals(r.getStatus()));
    }

    public void requireOwner() {
        if (!elevated()) deny("仅老板可修改权限菜单定义");
    }

    public void createRole(String code) {
        if ((code != null && code.startsWith("tavern_")) || "super_admin".equals(code)) {
            if (!elevated()) deny("预置角色仅老板可创建");
        }
    }

    public void changeRole(Long id, String code, boolean deleting, boolean disabling) {
        RoleDO role = roles.selectById(id);
        if (role == null) deny("角色不存在");
        if ((role.getCode() != null && role.getCode().startsWith("tavern_")) && code != null && !code.equals(role.getCode())) {
            deny("预置角色标识不能修改");
        }
        if (code != null && !Objects.equals(code, role.getCode())) createRole(code);
        if (!elevated()) {
            if (highest(role) || userRoles(actor()).stream().anyMatch(r -> r.getId().equals(id))) {
                deny("不能修改最高管理角色或本人正在使用的角色");
            }
            requireMenuCeiling(roleMenus.selectListByRoleId(id).stream().map(RoleMenuDO::getMenuId).collect(Collectors.toSet()));
        }
        if (deleting && !userRoles.selectListByRoleIds(Set.of(id)).isEmpty()) deny("角色仍有关联账号，请先调整账号角色");
        if ((deleting || disabling) && highest(role)) requireAnotherHighest(null, id);
    }

    public void assignMenus(Long id, Set<Long> ids) {
        changeRole(id, null, false, false);
        requireMenuCeiling(ids);
        RoleDO role = roles.selectById(id);
        if ("tavern_owner".equals(role.getCode())) {
            Set<String> granted = ids == null || ids.isEmpty() ? Set.of() : menus.selectBatchIds(ids).stream()
                    .map(MenuDO::getPermission).collect(Collectors.toSet());
            if (!granted.containsAll(Set.of("system:user:query", "system:role:query", "system:permission:assign-user-role", "system:permission:assign-role-menu"))) {
                deny("老板角色必须保留账号、角色查询及授权入口");
            }
        }
    }

    private void requireMenuCeiling(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) return;
        List<MenuDO> selected = menus.selectBatchIds(ids);
        if (selected.size() != ids.size() || selected.stream().anyMatch(m -> !Integer.valueOf(0).equals(m.getStatus()))) {
            deny("权限菜单不存在或已停用");
        }
        if (elevated()) return;
        Set<Long> allowed = new HashSet<>();
        for (RoleDO role : userRoles(actor())) {
            if (Integer.valueOf(0).equals(role.getStatus())) {
                roleMenus.selectListByRoleId(role.getId()).forEach(m -> allowed.add(m.getMenuId()));
            }
        }
        if (!allowed.containsAll(ids)) deny("不能授予本人未持有的权限");
    }

    public void assignRoles(Long userId, Set<Long> ids) {
        changeUser(userId, false);
        Set<Long> selected = ids == null ? Set.of() : ids;
        List<RoleDO> next = selected.isEmpty() ? List.of() : roles.selectBatchIds(selected);
        if (next.size() != selected.size() || next.stream().anyMatch(r -> !Integer.valueOf(0).equals(r.getStatus()))) {
            deny("角色不存在或已停用");
        }
        if (!elevated()) {
            if (next.stream().anyMatch(this::highest)) deny("仅老板可分配最高管理角色");
            for (RoleDO role : next) {
                requireMenuCeiling(roleMenus.selectListByRoleId(role.getId()).stream().map(RoleMenuDO::getMenuId).collect(Collectors.toSet()));
            }
        }
        boolean wasHighest = userRoles(userId).stream().anyMatch(r -> highest(r) && Integer.valueOf(0).equals(r.getStatus()));
        boolean remainsHighest = next.stream().anyMatch(this::highest);
        if (wasHighest && !remainsHighest) requireAnotherHighest(userId, null);
    }

    public void changeUser(Long id, boolean removing) {
        if (users.selectById(id) == null) deny("账号不存在");
        boolean top = userRoles(id).stream().anyMatch(this::highest);
        if (!elevated() && (top || Objects.equals(id, actor()))) deny("不能管理最高管理账号或修改本人管理权限");
        if (removing && top) requireAnotherHighest(id, null);
    }

    private void requireAnotherHighest(Long excludedUser, Long excludedRole) {
        for (RoleDO role : roles.selectList()) {
            if (!highest(role) || !Integer.valueOf(0).equals(role.getStatus()) || Objects.equals(role.getId(), excludedRole)) continue;
            for (UserRoleDO binding : userRoles.selectListByRoleIds(Set.of(role.getId()))) {
                var user = users.selectById(binding.getUserId());
                if (user != null && Integer.valueOf(0).equals(user.getStatus()) && !Objects.equals(user.getId(), excludedUser)) return;
            }
        }
        deny("至少保留一个有效的老板或超级管理员账号");
    }

    private void deny(String message) { throw new ServiceException(403, message); }
}

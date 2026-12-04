package co.yixiang.yshop.module.order.service.dineorder;

import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.order.controller.app.staff.StaffTableOperationController;
import co.yixiang.yshop.module.order.controller.admin.dineorder.vo.TableMergeReleaseReqVO;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class TableMergeReleaseAuthorizationTest {
    @Configuration @EnableMethodSecurity
    static class Config {
        @Bean SecurityFrameworkService ss() { return mock(SecurityFrameworkService.class); }
        @Bean StaffTableOperationController controller(TableOperationService operations, StaffDineOrderAccessService access) {
            return new StaffTableOperationController(operations, access);
        }
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void anonymousAndStaffWithoutTableOperationPermissionCannotMerge() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getBeanFactory().registerSingleton("operations", mock(TableOperationService.class));
            context.getBeanFactory().registerSingleton("access", mock(StaffDineOrderAccessService.class));
            context.register(Config.class); context.refresh();
            var controller = context.getBean(StaffTableOperationController.class);
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test", "anonymous", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            assertThrows(AccessDeniedException.class, () -> controller.mergeAndRelease(new TableMergeReleaseReqVO()));
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("staff", "unused", AuthorityUtils.NO_AUTHORITIES));
            assertThrows(AccessDeniedException.class, () -> controller.mergeAndRelease(new TableMergeReleaseReqVO()));
            verifyNoInteractions(context.getBean(TableOperationService.class), context.getBean(StaffDineOrderAccessService.class));
        }
    }

    @Test void tableAccessFailureStopsMergeBeforeServiceCall() {
        var operations = mock(TableOperationService.class);
        var access = mock(StaffDineOrderAccessService.class);
        var controller = new StaffTableOperationController(operations, access);
        var req = new TableMergeReleaseReqVO(); req.setSourceTableId(1L); req.setTargetTableId(2L);
        doThrow(new co.yixiang.yshop.framework.common.exception.ServiceException(403, "员工或桌台权限失效")).when(access).requireTable(2L);
        assertThrows(co.yixiang.yshop.framework.common.exception.ServiceException.class, () -> controller.mergeAndRelease(req));
        verifyNoInteractions(operations);
    }
}

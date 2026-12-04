package co.yixiang.yshop.module.store.service.setting;

import co.yixiang.yshop.framework.security.core.LoginUser;
import co.yixiang.yshop.framework.security.core.service.SecurityFrameworkService;
import co.yixiang.yshop.module.store.controller.admin.setting.StoreBusinessScheduleController;
import co.yixiang.yshop.module.store.controller.admin.setting.StoreBusinessScheduleVO;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StoreBusinessScheduleAuthorizationTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean SecurityFrameworkService ss(){return mock(SecurityFrameworkService.class);}
        @Bean StoreBusinessScheduleService service(){return mock(StoreBusinessScheduleService.class);}
        @Bean StoreBusinessScheduleController controller(StoreBusinessScheduleService service){return new StoreBusinessScheduleController(service);}
    }
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    @Test void anonymousCannotReadOrSaveEvenIfPermissionServiceAllows(){
        try(var context=new AnnotationConfigApplicationContext(Config.class)){
            SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("test","guest",AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
            when(context.getBean(SecurityFrameworkService.class).hasPermission(anyString())).thenReturn(true);
            var controller=context.getBean(StoreBusinessScheduleController.class);
            assertThrows(AccessDeniedException.class,()->controller.get(1L));assertThrows(AccessDeniedException.class,()->controller.save(new StoreBusinessScheduleVO()));
            verifyNoInteractions(context.getBean(StoreBusinessScheduleService.class));
        }
    }
    @Test void authenticatedStaffNeedsShopUpdatePermission(){
        try(var context=new AnnotationConfigApplicationContext(Config.class)){
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(3L).setUserType(2).setShopId(1L),"",List.of()));
            var controller=context.getBean(StoreBusinessScheduleController.class);var req=new StoreBusinessScheduleVO();
            assertThrows(AccessDeniedException.class,()->controller.get(1L));assertThrows(AccessDeniedException.class,()->controller.save(req));
            verifyNoInteractions(context.getBean(StoreBusinessScheduleService.class));
            when(context.getBean(SecurityFrameworkService.class).hasPermission("store:shop:update")).thenReturn(true);
            controller.get(1L);controller.save(req);verify(context.getBean(StoreBusinessScheduleService.class)).get(1L);verify(context.getBean(StoreBusinessScheduleService.class)).save(req);
        }
    }
}

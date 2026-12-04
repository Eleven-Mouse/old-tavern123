package co.yixiang.yshop.module.infra.framework.security.config;

import co.yixiang.yshop.framework.security.config.SecurityProperties;
import co.yixiang.yshop.framework.security.config.YshopSecurityAutoConfiguration;
import co.yixiang.yshop.framework.security.config.AuthorizeRequestsCustomizer;
import co.yixiang.yshop.framework.web.config.WebProperties;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OperationsEndpointSecurityTest {
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.getEnvironment().getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource(
                "test", java.util.Map.of("spring.boot.admin.context-path", "/admin")));
        context.register(WebConfig.class, SecurityConfiguration.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
    }

    @AfterEach
    void close() {
        context.close();
    }

    @Test
    void healthAndPublicFilesRemainAvailable() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(content().string("UP"));
        mvc.perform(get("/admin-api/infra/file/1/get/menu.png")).andExpect(status().isOk());
    }

    @Test
    void anonymousRequestsCannotReachOperationsEndpointsOrDocs() throws Exception {
        for (String path : new String[]{"/actuator/env", "/druid/index.html", "/admin/applications", "/v3/api-docs"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void businessLoginDoesNotGrantOperationsAccess() throws Exception {
        String basic = "Basic " + Base64.getEncoder().encodeToString("operator:password".getBytes(StandardCharsets.UTF_8));
        for (String path : new String[]{"/actuator/env", "/actuator", "/druid/index.html", "/admin/applications"}) {
            mvc.perform(get(path).header("Authorization", basic)).andExpect(status().isForbidden());
        }
    }

    @Test
    void mockCannotStartOutsideStandaloneLocalProfile() throws Exception {
        var config = new YshopSecurityAutoConfiguration();
        var properties = new SecurityProperties();
        properties.setMockEnable(true);
        ReflectionTestUtils.setField(config, "securityProperties", properties);
        for (String[] profiles : new String[][]{{}, {"prod"}, {"dev"}, {"local", "prod"}, {"local", "dev"}}) {
            var environment = new MockEnvironment();
            environment.setActiveProfiles(profiles);
            assertThrows(IllegalStateException.class, () -> config.securityEnvironmentGuard(environment).afterPropertiesSet());
        }
        var local = new MockEnvironment();
        local.setActiveProfiles("local");
        assertDoesNotThrow(() -> config.securityEnvironmentGuard(local).afterPropertiesSet());
        properties.setMockEnable(false);
        local.setActiveProfiles("prod");
        assertDoesNotThrow(() -> config.securityEnvironmentGuard(local).afterPropertiesSet());
    }

    @Configuration
    @EnableWebSecurity
    @EnableWebMvc
    static class WebConfig {
        @Bean
        SecurityFilterChain chain(HttpSecurity http,
                @Qualifier("infraAuthorizeRequestsCustomizer") AuthorizeRequestsCustomizer rules) throws Exception {
            http.csrf(csrf -> csrf.disable()).httpBasic(Customizer.withDefaults());
            http.exceptionHandling(errors -> errors.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
            http.authorizeHttpRequests(rules::customize);
            http.authorizeHttpRequests(registry -> registry.anyRequest().authenticated());
            return http.build();
        }

        @Bean
        WebProperties webProperties() {
            return new WebProperties();
        }

        @Bean
        UserDetailsService users() {
            return new InMemoryUserDetailsManager(User.withUsername("operator").password("{noop}password").roles("USER").build());
        }

        @Bean
        Endpoints endpoints() {
            return new Endpoints();
        }
    }

    @RestController
    static class Endpoints {
        @GetMapping("/actuator/health")
        String health() { return "UP"; }

        @GetMapping("/admin-api/infra/file/1/get/menu.png")
        String file() { return "test-image"; }
    }
}

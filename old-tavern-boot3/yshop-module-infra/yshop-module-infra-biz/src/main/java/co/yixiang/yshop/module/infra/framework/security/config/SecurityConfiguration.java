package co.yixiang.yshop.module.infra.framework.security.config;

import co.yixiang.yshop.framework.security.config.AuthorizeRequestsCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;

/**
 * Infra 模块的 Security 配置
 */
@Configuration(proxyBeanMethods = false, value = "infraSecurityConfiguration")
public class SecurityConfiguration {

    @Value("${spring.boot.admin.context-path:}")
    private String adminSeverContextPath;

    @Bean("infraAuthorizeRequestsCustomizer")
    public AuthorizeRequestsCustomizer authorizeRequestsCustomizer() {
        return new AuthorizeRequestsCustomizer() {

            @Override
            public void customize(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry registry) {
                // Swagger 接口文档
                registry.requestMatchers("/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**",
                        "/swagger-resources/**", "/webjars/**", "/*/api-docs").authenticated();
                // 只公开健康摘要；敏感运维端点不接受业务登录态访问。
                registry.requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/liveness",
                        "/actuator/health/readiness").permitAll();
                registry.requestMatchers("/actuator", "/actuator/**", "/druid/**").denyAll();
                if (adminSeverContextPath != null && !adminSeverContextPath.isBlank()) {
                    registry.requestMatchers(adminSeverContextPath, adminSeverContextPath + "/**").denyAll();
                }
                // 文件读取
                registry.requestMatchers(buildAdminApi("/infra/file/*/get/**")).permitAll();
            }

        };
    }

}

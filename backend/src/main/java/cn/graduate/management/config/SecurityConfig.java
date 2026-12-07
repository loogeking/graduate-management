package cn.graduate.management.config;

import cn.graduate.management.auth.ActiveAccountFilter;
import cn.graduate.management.auth.AuthService;
import cn.graduate.management.common.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain apiSecurityFilterChain(
            HttpSecurity http,
            ObjectMapper objectMapper,
            AuthService authService,
            CsrfTokenRepository csrfTokenRepository
    ) throws Exception {
        http
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/me/destination-eligibility")
                        .hasRole("STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/me/destination-submissions/validate")
                        .hasRole("STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/me/destination-submissions")
                        .hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/me/destination-submissions")
                        .hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/me/current-destination")
                        .hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/admin/current-destinations/*")
                        .hasAnyRole("ADMIN", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/admin/current-destinations/*")
                        .hasAnyRole("ADMIN", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/admin/current-destinations/*")
                        .hasAnyRole("ADMIN", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/admin/current-destinations/*")
                        .hasAnyRole("ADMIN", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/admin/destination-submissions", "/api/admin/destination-submissions/*")
                        .hasAnyRole("ADMIN", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/admin/destination-submissions/*/review")
                        .hasAnyRole("ADMIN", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/admin/graduate-records")
                        .hasAnyRole("ADMIN", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/alumni-circle", "/api/alumni-circle/filters")
                        .hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/admin/statistics/destinations")
                        .hasAnyRole("ADMIN", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/admin/users")
                        .hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/colleges")
                        .hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/colleges/*")
                        .hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/colleges", "/api/majors")
                        .hasAnyRole("ADMIN", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/majors")
                        .hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/majors/*")
                        .hasRole("SUPER_ADMIN")
                        .anyRequest().authenticated()
                )
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                )
                .formLogin(form -> form.disable())
                .httpBasic(httpBasic -> httpBasic.disable())
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                            objectMapper.writeValue(
                                    response.getOutputStream(),
                                    new ApiResponse<Void>(
                                            "AUTHENTICATION_REQUIRED",
                                            "认证失败或登录状态已失效",
                                            null
                                    )
                            );
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                            if (accessDeniedException instanceof CsrfException) {
                                objectMapper.writeValue(
                                        response.getOutputStream(),
                                        new ApiResponse<Void>(
                                                "CSRF_VALIDATION_FAILED",
                                                "请求校验失败，请刷新页面后重试",
                                                null
                                        )
                                );
                                return;
                            }
                            objectMapper.writeValue(
                                    response.getOutputStream(),
                                    new ApiResponse<Void>("FORBIDDEN", "当前角色无权执行该操作", null)
                            );
                        })
                )
                .addFilterAfter(
                        new ActiveAccountFilter(authService, objectMapper),
                        SecurityContextHolderFilter.class
                );
        return http.build();
    }

    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookiePath("/");
        return repository;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetailsService() {
        return new InMemoryUserDetailsManager();
    }
}

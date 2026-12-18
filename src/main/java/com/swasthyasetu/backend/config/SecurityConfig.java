package com.swasthyasetu.backend.config;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.DispatcherType;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;

@Configuration
public class SecurityConfig {

    private final TokenAuthFilter tokenAuthFilter;

    public SecurityConfig(TokenAuthFilter tokenAuthFilter) {
        this.tokenAuthFilter = tokenAuthFilter;
    }

    @Bean
    static FilterRegistrationBean<TokenAuthFilter> tokenAuthFilterRegistration(
            TokenAuthFilter filter
    ) {
        FilterRegistrationBean<TokenAuthFilter> registration =
                new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) ->
                                writeJson(response, HttpServletResponse.SC_UNAUTHORIZED,
                                        "{\"error\":\"Unauthorized\"}")
                        )
                        .accessDeniedHandler((request, response, exception) ->
                                writeJson(response, HttpServletResponse.SC_FORBIDDEN,
                                        "{\"error\":\"Forbidden\"}")
                        )
                )
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(
                                "/api/health",
                                "/api/auth/login",
                                "/api/v2/surveys"
                        ).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/change-password")
                        .hasAnyRole("NGO", "ADMIN")
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/surveys").permitAll()
                        .requestMatchers("/api/analytics/export/**")
                        .hasAnyRole("NGO", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/analytics/**")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v2/analytics/**")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v2/public/impact-feed")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/resources/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/resources/suggest").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/camps/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v2/camps/*/outcome")
                        .hasAnyRole("NGO", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v2/camps/*/outcome")
                        .hasAnyRole("NGO", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v2/camps/*/impact")
                        .hasAnyRole("NGO", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v2/camps/recommendations")
                        .hasAnyRole("NGO", "ADMIN")
                        .requestMatchers("/api/surveys", "/api/surveys/**")
                        .hasAnyRole("NGO", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/resources",
                                "/api/resources/**")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/resources/**",
                                "/api/camps/**")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/resources/**")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/resources/**")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/camps/**")
                        .hasAnyRole("NGO", "ADMIN")
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v2/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/camps").hasAnyRole("NGO", "ADMIN")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(tokenAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private static void writeJson(
            HttpServletResponse response,
            int status,
            String body
    ) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write(body);
    }
}
